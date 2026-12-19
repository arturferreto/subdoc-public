package com.arturferreto.subdoc;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Profiles;

@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
public class SubdocApiApplication {

  public static void main(String[] args) {
    ConfigurableApplicationContext context =
        SpringApplication.run(SubdocApiApplication.class, args);
    if (context.getEnvironment().acceptsProfiles(Profiles.of("bootstrap"))) {
      System.exit(SpringApplication.exit(context));
    }
  }
}
