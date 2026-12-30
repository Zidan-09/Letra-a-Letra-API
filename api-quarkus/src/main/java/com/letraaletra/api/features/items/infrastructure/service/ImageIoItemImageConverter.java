package com.letraaletra.api.features.items.infrastructure.service;

import jakarta.inject.Qualifier;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Qualifica o {@code ItemImageConverter} via ImageIO (JVM; sem {@code quarkus-awt} em Native). */
@Qualifier
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.FIELD, ElementType.PARAMETER, ElementType.METHOD})
public @interface ImageIoItemImageConverter {
}
