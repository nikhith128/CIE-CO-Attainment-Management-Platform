package com.cie.attainment.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.bind.annotation.RestController;

/**
 * Enforces architectural boundaries on compiled classes.
 */
class ArchitectureBoundaryTest {

    @Test
    void controllersNeverInjectRepositoriesOrJdbcDirectly() throws ClassNotFoundException {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));

        Set<BeanDefinition> controllers = scanner.findCandidateComponents("com.cie.attainment");
        assertThat(controllers).isNotEmpty();

        for (BeanDefinition candidate : controllers) {
            Class<?> controller = Class.forName(candidate.getBeanClassName());
            for (Constructor<?> constructor : controller.getDeclaredConstructors()) {
                for (Class<?> paramType : constructor.getParameterTypes()) {
                    assertThat(paramType.getSimpleName())
                            .as("Controller %s must not inject repository %s",
                                    controller.getSimpleName(), paramType.getSimpleName())
                            .doesNotEndWith("Repository");
                    assertThat(paramType)
                            .as("Controller %s must not inject NamedParameterJdbcTemplate",
                                    controller.getSimpleName())
                            .isNotEqualTo(NamedParameterJdbcTemplate.class);
                }
            }
            for (Field field : controller.getDeclaredFields()) {
                assertThat(field.getType().getSimpleName()).doesNotEndWith("Repository");
                assertThat(field.getType()).isNotEqualTo(NamedParameterJdbcTemplate.class);
            }
        }
    }

    @Test
    void doesNotShipUnapprovedAcademicCoreClasses() {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter((metadataReader, factory) -> true);

        Set<BeanDefinition> allClasses = scanner.findCandidateComponents("com.cie.attainment");
        assertThat(allClasses)
                .extracting(BeanDefinition::getBeanClassName)
                .noneMatch(name -> name.startsWith("com.cie.attainment.attainment.")
                        || name.startsWith("com.cie.attainment.survey.")
                        || name.startsWith("com.cie.attainment.actionplan."));
    }
}
