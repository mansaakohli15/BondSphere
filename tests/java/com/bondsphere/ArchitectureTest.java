package com.bondsphere;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

/** Enforces dependency boundaries keeping the financial core free of framework and DB code. */
class ArchitectureTest {

    private static final JavaClasses MAIN_CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.bondsphere");

    @Test
    void financialCoreDependsOnNeitherSpringNorSqlNorPresentation() {
        noClasses()
                .that().resideInAnyPackage(
                        "com.bondsphere.domain..",
                        "com.bondsphere.daycount..",
                        "com.bondsphere.calendar..",
                        "com.bondsphere.schedule..",
                        "com.bondsphere.pricing..",
                        "com.bondsphere.validation..",
                        "com.bondsphere.marketdata..",
                        "com.bondsphere.risk..",
                        "com.bondsphere.scenario..",
                        "com.bondsphere.demand..",
                        "com.bondsphere.analytics..",
                        "com.bondsphere.audit..",
                        "com.bondsphere.batch..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework..",
                        "jakarta..",
                        "java.sql..",
                        "javax.sql..",
                        "com.bondsphere.api..",
                        "com.bondsphere.persistence..")
                .check(MAIN_CLASSES);
    }

    @Test
    void calculationPackagesDoNotDependOnCliOrWebApp() {
        noClasses()
                .that().resideInAnyPackage(
                        "com.bondsphere.domain..",
                        "com.bondsphere.daycount..",
                        "com.bondsphere.calendar..",
                        "com.bondsphere.schedule..",
                        "com.bondsphere.pricing..",
                        "com.bondsphere.validation..",
                        "com.bondsphere.marketdata..",
                        "com.bondsphere.risk..",
                        "com.bondsphere.scenario..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "com.bondsphere.app..",
                        "com.bondsphere.api..",
                        "com.bondsphere.persistence..")
                .check(MAIN_CLASSES);
    }
}
