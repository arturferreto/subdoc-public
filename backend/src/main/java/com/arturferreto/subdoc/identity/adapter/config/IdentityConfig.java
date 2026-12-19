package com.arturferreto.subdoc.identity.adapter.config;

import com.arturferreto.subdoc.identity.application.AcceptTerms;
import com.arturferreto.subdoc.identity.application.BootstrapFirstAdmin;
import com.arturferreto.subdoc.identity.application.CreateUser;
import com.arturferreto.subdoc.identity.application.GetDeactivationImpact;
import com.arturferreto.subdoc.identity.application.GetMe;
import com.arturferreto.subdoc.identity.application.ResetUserAccess;
import com.arturferreto.subdoc.identity.application.ResolveCurrentUser;
import com.arturferreto.subdoc.identity.application.StartSession;
import com.arturferreto.subdoc.identity.application.UpdateUser;
import com.arturferreto.subdoc.identity.application.port.DeactivationCascade;
import com.arturferreto.subdoc.identity.application.port.DeviceRegistry;
import com.arturferreto.subdoc.identity.application.port.IdentityProviderAdmin;
import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.EmailDomainPolicy;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class IdentityConfig {

  @Bean
  EmailDomainPolicy emailDomainPolicy(AuthProperties properties) {
    return new EmailDomainPolicy(
        properties.allowedEmailDomains(),
        properties.blockedEmailDomains(),
        properties.allowedEmails());
  }

  @Bean
  StartSession startSession(
      IdentityStore store,
      IdentityProviderAdmin providerAdmin,
      EmailDomainPolicy domainPolicy,
      Clock clock) {
    return new StartSession(store, providerAdmin, domainPolicy, clock);
  }

  @Bean
  ResolveCurrentUser resolveCurrentUser(IdentityStore store, EmailDomainPolicy domainPolicy) {
    return new ResolveCurrentUser(store, domainPolicy);
  }

  @Bean
  GetMe getMe(IdentityStore store) {
    return new GetMe(store);
  }

  @Bean
  AcceptTerms acceptTerms(IdentityStore store, Clock clock) {
    return new AcceptTerms(store, clock);
  }

  @Bean
  BootstrapFirstAdmin bootstrapFirstAdmin(
      IdentityStore store, EmailDomainPolicy domainPolicy, Clock clock) {
    return new BootstrapFirstAdmin(store, domainPolicy, clock);
  }

  @Bean
  CreateUser createUser(IdentityStore store, EmailDomainPolicy domainPolicy, Clock clock) {
    return new CreateUser(store, domainPolicy, clock);
  }

  @Bean
  UpdateUser updateUser(
      IdentityStore store,
      IdentityProviderAdmin providerAdmin,
      DeviceRegistry devices,
      DeactivationCascade cascade,
      Clock clock) {
    return new UpdateUser(store, providerAdmin, devices, cascade, clock);
  }

  @Bean
  GetDeactivationImpact getDeactivationImpact(IdentityStore store, DeactivationCascade cascade) {
    return new GetDeactivationImpact(store, cascade);
  }

  @Bean
  ResetUserAccess resetUserAccess(
      IdentityStore store,
      IdentityProviderAdmin providerAdmin,
      DeviceRegistry devices,
      Clock clock) {
    return new ResetUserAccess(store, providerAdmin, devices, clock);
  }
}
