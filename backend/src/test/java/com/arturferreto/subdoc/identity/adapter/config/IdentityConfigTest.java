package com.arturferreto.subdoc.identity.adapter.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.identity.domain.EmailDomainPolicy;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class IdentityConfigTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(
              AutoConfigurations.of(
                  ConfigurationPropertiesAutoConfiguration.class,
                  ValidationAutoConfiguration.class))
          .withUserConfiguration(DomainPolicyOnly.class);

  @Test
  void refusesToStartWithoutTheAllowedDomain() {
    runner.run(context -> assertThat(context).hasFailed());
  }

  @Test
  void readsBothDomainsFromTheEnvironmentStyleProperties() {
    runner
        .withPropertyValues(
            "app.auth.allowed-email-domains=School.Example,students.school.example",
            "app.auth.blocked-email-domains=alumni.school.example")
        .run(
            context -> {
              EmailDomainPolicy policy = context.getBean(EmailDomainPolicy.class);
              assertThat(policy.allowedDomains())
                  .containsExactlyInAnyOrder("school.example", "students.school.example");
              assertThat(policy.blockedDomains()).containsExactly("alumni.school.example");
            });
  }

  @Test
  void readsTheAllowedAddressesAndAnEmptyValueAllowsNone() {
    runner
        .withPropertyValues(
            "app.auth.allowed-email-domains=school.example",
            "app.auth.allowed-emails=Bia@Students.School.Example")
        .run(
            context ->
                assertThat(context.getBean(EmailDomainPolicy.class).allowedEmails())
                    .containsExactly("bia@students.school.example"));
    runner
        .withPropertyValues(
            "app.auth.allowed-email-domains=school.example", "app.auth.allowed-emails=")
        .run(
            context ->
                assertThat(context.getBean(EmailDomainPolicy.class).allowedEmails()).isEmpty());
  }

  @Test
  void refusesToStartWhenTheAllowedDomainIsAlsoBlocked() {
    runner
        .withPropertyValues(
            "app.auth.allowed-email-domains=school.example",
            "app.auth.blocked-email-domains=school.example")
        .run(context -> assertThat(context).hasFailed());
  }

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties(AuthProperties.class)
  static class DomainPolicyOnly {

    @Bean
    EmailDomainPolicy emailDomainPolicy(AuthProperties properties) {
      return new IdentityConfig().emailDomainPolicy(properties);
    }
  }
}
