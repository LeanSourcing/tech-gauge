package com.lean.techgauge.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables {@code @Scheduled} jobs in all modules. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class SchedulingConfig {
}
