package com.arturferreto.subdoc.platform.firebase;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.firebase")
public record FirebaseProperties(String projectId) {}
