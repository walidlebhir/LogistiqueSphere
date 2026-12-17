package org.saas.logisphere;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Vérifie l'architecture en couches de chaque module (controller → service → infrastructure/repository →
 * infrastructure/entity, dto pour les échanges) et les frontières entre modules : pas de cycle, un module
 * n'utilise que les packages {@code service} et {@code dto} des modules déclarés dans son {@code package-info.java}.
 */
class ArchitectureTest {

    private static final ApplicationModules MODULES = ApplicationModules.of(LogisphereApplication.class);
    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("org.saas.logisphere");

    @Test
    void modulesRespectTheirBoundaries() {
        MODULES.verify();
    }

    @Test
    void noLegacyJavaxPersistence() {
        ArchRule rule = noClasses().should().dependOnClassesThat().resideInAPackage("javax.persistence..");
        rule.check(CLASSES);
    }

    @Test
    void dtosDoNotExposeJpaEntities() {
        ArchRule rule = noClasses().that().resideInAPackage("..dto..")
                .should().beAnnotatedWith(jakarta.persistence.Entity.class)
                .orShould().dependOnClassesThat().areAnnotatedWith(jakarta.persistence.Entity.class);
        rule.check(CLASSES);
    }

    @Test
    void controllersGoThroughServices() {
        ArchRule rule = noClasses().that().resideInAPackage("..controller..")
                .should().dependOnClassesThat().resideInAnyPackage("..infrastructure.repository..",
                        "..infrastructure.entity..");
        rule.check(CLASSES);
    }

    @Test
    void entitiesDoNotDependOnUpperLayers() {
        ArchRule rule = noClasses().that().resideInAPackage("..infrastructure.entity..")
                .should().dependOnClassesThat().resideInAnyPackage("..controller..", "..service..",
                        "org.springframework.web..");
        rule.check(CLASSES);
    }

    @Test
    void writeModuleDocumentation() {
        new Documenter(MODULES).writeModulesAsPlantUml().writeIndividualModulesAsPlantUml();
    }
}
