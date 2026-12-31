package com.portfolio;

import com.portfolio.entity.User;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaParameter;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

/** Which layer may use which, see "Architecture" in the README. */
class ArchitectureTest {

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.portfolio");

    /** Without the enums, which are values and may be used everywhere. */
    private static final DescribedPredicate<JavaClass> ENTITY = resideInAPackage("com.portfolio.entity..")
            .and(DescribedPredicate.not(resideInAPackage("com.portfolio.entity.enums..")))
            .as("an entity");

    @Test
    void eachLayerIsUsedOnlyByThoseAboveIt() {
        layeredArchitecture().consideringOnlyDependenciesInLayers()
                .layer("Configuration").definedBy("com.portfolio.configuration..")
                .layer("Controller").definedBy("com.portfolio.controller..")
                .layer("Service").definedBy("com.portfolio.service..")
                .layer("Mapper").definedBy("com.portfolio.mapper..")
                .layer("Repository").definedBy("com.portfolio.repository..")
                .whereLayer("Configuration").mayNotBeAccessedByAnyLayer()
                .whereLayer("Controller").mayNotBeAccessedByAnyLayer()
                .whereLayer("Service").mayOnlyBeAccessedByLayers("Controller", "Configuration")
                .whereLayer("Mapper").mayOnlyBeAccessedByLayers("Service")
                .whereLayer("Repository").mayOnlyBeAccessedByLayers("Service", "Configuration")
                .check(CLASSES);
    }

    @Test
    void entitiesDependOnNoOtherLayer() {
        noClasses().that().resideInAPackage("com.portfolio.entity..")
                .should().dependOnClassesThat(resideInAPackage("com.portfolio..")
                        .and(DescribedPredicate.not(resideInAPackage("com.portfolio.entity.."))))
                .check(CLASSES);
    }

    @Test
    void dtosContainNoEntities() {
        noClasses().that().resideInAPackage("com.portfolio.dto..").should().dependOnClassesThat(ENTITY).check(CLASSES);
    }

    /** They know the user who is signed in, but no other entity. */
    @Test
    void controllersUseNoEntityButTheUser() {
        noClasses().that().resideInAPackage("com.portfolio.controller..")
                .should().dependOnClassesThat(ENTITY.and(DescribedPredicate.not(JavaClass.Predicates.type(User.class))))
                .check(CLASSES);
    }

    @Test
    void endpointsNeitherTakeNorReturnAnEntity() {
        methods().that().areDeclaredInClassesThat().resideInAPackage("com.portfolio.controller..").and().arePublic()
                .should(new ArchCondition<>("neither take nor return an entity, except for the signed-in user") {
                    @Override
                    public void check(JavaMethod method, ConditionEvents events) {
                        boolean returned = method.getReturnType().getAllInvolvedRawTypes().stream().anyMatch(ENTITY);
                        boolean taken = method.getParameters().stream()
                                .filter(parameter -> !parameter.isAnnotatedWith(AuthenticationPrincipal.class))
                                .map(JavaParameter::getType)
                                .anyMatch(type -> type.getAllInvolvedRawTypes().stream().anyMatch(ENTITY));
                        if (returned || taken) {
                            events.add(SimpleConditionEvent.violated(method, method.getFullName()
                                    + (returned ? " returns" : " takes") + " an entity"));
                        }
                    }
                })
                .check(CLASSES);
    }
}
