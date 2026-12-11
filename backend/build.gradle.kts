plugins {
	id("org.springframework.boot") version "3.3.4"
	id("io.spring.dependency-management") version "1.1.6"
	java
}

group = "com.teachingassistant"
version = "0.0.1-SNAPSHOT"
description = "Year 4 Teacher Assistant — backend (see docs/technical-spec.md)"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(21)
	}
}

repositories {
	mavenCentral()
}

dependencies {
	implementation("org.springframework.boot:spring-boot-starter-web")
	implementation("org.springframework.boot:spring-boot-starter-data-jpa")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	runtimeOnly("org.postgresql:postgresql")
	implementation("org.flywaydb:flyway-core")
	runtimeOnly("org.flywaydb:flyway-database-postgresql")

	// Direct Anthropic Java SDK — not Spring AI. See docs/technical-spec.md §4.
	implementation("com.anthropic:anthropic-java:2.34.0")

	// Builds lesson decks (.pptx) from the master template. See delivery.DeckService.
	implementation("org.apache.poi:poi-ooxml:5.4.1")

	compileOnly("org.projectlombok:lombok")
	annotationProcessor("org.projectlombok:lombok")

	testImplementation("org.springframework.boot:spring-boot-starter-test")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test> {
	useJUnitPlatform()
}
