package com.portfolio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.portfolio.entity.User;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.domain.JavaParameterizedType;
import com.tngtech.archunit.core.domain.JavaType;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.library.Architectures.LayeredArchitecture;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.RequestMapping;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

/** Which layer may use which is in sonar-architecture.json, the rest is here. See "Architecture" in the README. */
class ArchitectureTest {

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.portfolio");

    /** Without the enums, which are values and may be used everywhere. */
    private static final DescribedPredicate<JavaClass> ENTITY = resideInAPackage("com.portfolio.entity..")
            .and(DescribedPredicate.not(resideInAPackage("com.portfolio.entity.enums..")))
            .as("an entity");

    /** Every package belongs to a layer there, so a new one fails until it is added. */
    @Test
    void layersUseOnlyWhatTheIntendedArchitectureAllows() throws IOException {
        JsonNode intended = new ObjectMapper().readTree(new File("sonar-architecture.json")).at("/perspectives/0");
        Map<String, List<String>> allowed = new LinkedHashMap<>();
        LayeredArchitecture layers = layeredArchitecture().consideringOnlyDependenciesInLayers();
        for (JsonNode group : intended.get("groups")) {
            String layer = group.get("label").asText();
            allowed.put(layer, new ArrayList<>());
            // SonarCloud writes com.portfolio.dto.** for what ArchUnit writes com.portfolio.dto..
            layers = layers.layer(layer).definedBy(group.at("/patterns/0").asText().replaceFirst("\\.\\*\\*$", ".."));
        }
        intended.get("constraints").forEach(use -> allowed.get(use.get("from").asText()).add(use.get("to").asText()));
        for (Map.Entry<String, List<String>> layer : allowed.entrySet()) {
            LayeredArchitecture.LayerDependencySpecification uses = layers.whereLayer(layer.getKey());
            layers = layer.getValue().isEmpty() ? uses.mayNotAccessAnyLayer()
                    : uses.mayOnlyAccessLayers(layer.getValue().toArray(String[]::new));
        }
        // only the application class is in com.portfolio itself
        layers.ensureAllClassesAreContainedInArchitectureIgnoring("com.portfolio").check(CLASSES);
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
        methods().that().areMetaAnnotatedWith(RequestMapping.class)
                .should(satisfy("neither take nor return an entity, except for the signed-in user", method -> {
                    boolean taken = method.getParameters().stream()
                            .filter(parameter -> !parameter.isAnnotatedWith(AuthenticationPrincipal.class))
                            .anyMatch(parameter -> involvesEntity(parameter.getType()));
                    return !taken && !involvesEntity(method.getReturnType());
                }))
                .check(CLASSES);
    }

    /** ResponseEntity&lt;?&gt; would hide an entity from the rule above. */
    @Test
    void endpointsSayWhatTheyReturn() {
        methods().that().areMetaAnnotatedWith(RequestMapping.class)
                .should(satisfy("say what they return", method -> {
                    JavaType returned = method.getReturnType();
                    if (returned.toErasure().isEquivalentTo(ResponseEntity.class)) {
                        return returned instanceof JavaParameterizedType response
                                && !response.getActualTypeArguments().get(0).toErasure().isEquivalentTo(Object.class);
                    }
                    return !returned.toErasure().isEquivalentTo(Object.class);
                }))
                .check(CLASSES);
    }

    /** Without this an entity could pass through a controller that never names its class. */
    @Test
    void controllersGetNoEntitiesFromServices() {
        noClasses().that().resideInAPackage("com.portfolio.controller..")
                .should().callMethodWhere(new DescribedPredicate<>("a service returns an entity") {
                    @Override
                    public boolean test(JavaMethodCall call) {
                        return call.getTargetOwner().getPackageName().startsWith("com.portfolio.service")
                                && call.getTarget().resolveMember().map(JavaMethod::getReturnType)
                                .filter(ArchitectureTest::involvesEntity).isPresent();
                    }
                })
                .check(CLASSES);
    }

    private static boolean involvesEntity(JavaType type) {
        return type.getAllInvolvedRawTypes().stream().anyMatch(ENTITY);
    }

    private static ArchCondition<JavaMethod> satisfy(String description, Predicate<JavaMethod> condition) {
        return new ArchCondition<>(description) {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                if (!condition.test(method)) {
                    events.add(SimpleConditionEvent.violated(method, method.getFullName() + " should " + description));
                }
            }
        };
    }
}
