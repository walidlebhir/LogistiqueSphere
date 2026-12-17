package org.saas.logisphere.shared.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Active les traitements planifiés ({@code @Scheduled}), par exemple la mise hors service quotidienne des
 * véhicules aux documents expirés. Désactivable avec {@code logisphere.jobs.enabled=false} (tests, instances
 * secondaires : avec plusieurs instances, un seul nœud doit exécuter les jobs ou il faut un verrou distribué).
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "logisphere.jobs.enabled", havingValue = "true", matchIfMissing = true)
class SchedulingConfiguration {
}
