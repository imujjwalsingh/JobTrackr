package com.jobtrackr;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Keeps the modular monolith modular. Without a check like this, "modules" erode into one big ball
 * the first time someone imports another module's repository for convenience.
 */
class ArchitectureTest {

    private static final List<String> MODULES =
            List.of("auth", "tracker", "jd", "resume", "matcher", "insights", "notification");

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.jobtrackr");

    /** A module may use another module only through its public API: the service and web.dto packages. */
    @Test
    void modulesOnlyUseEachOthersPublicApi() {
        for (String module : MODULES) {
            for (String other : MODULES) {
                if (module.equals(other)) {
                    continue;
                }
                String base = "com.jobtrackr." + other;
                noClasses().that().resideInAPackage("com.jobtrackr." + module + "..")
                        .should().dependOnClassesThat(resideInAPackage(base + "..")
                                .and(not(resideInAnyPackage(base + ".service..", base + ".web.dto.."))))
                        .as(module + " must use " + other + " only via " + other + ".service / " + other + ".web.dto")
                        .check(CLASSES);
            }
        }
    }

    @Test
    void sharedPackagesDoNotDependOnFeatureModules() {
        String[] features = MODULES.stream().map(m -> "com.jobtrackr." + m + "..").toArray(String[]::new);
        noClasses().that().resideInAnyPackage("com.jobtrackr.common..", "com.jobtrackr.ai..")
                .should().dependOnClassesThat().resideInAnyPackage(features)
                .check(CLASSES);
    }

    @Test
    void modulesHaveNoCycles() {
        slices().matching("com.jobtrackr.(*)..").should().beFreeOfCycles().check(CLASSES);
    }

    @Test
    void controllersDoNotTouchRepositories() {
        noClasses().that().haveSimpleNameEndingWith("Controller")
                .should().dependOnClassesThat().haveSimpleNameEndingWith("Repository")
                .check(CLASSES);
    }
}
