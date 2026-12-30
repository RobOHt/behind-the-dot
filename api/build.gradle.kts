plugins {
    java
    id("org.springframework.boot") version "4.2.1"
    id("org.openapi.generator") version "7.29.0"
}

group = "dev.robinzhong"
version = "1.0.0"

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }
repositories { mavenCentral() }

val codegen: SourceSet by sourceSets.creating

dependencies {
    implementation(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-jooq")
    implementation("org.springframework.boot:spring-boot-starter-liquibase")
    implementation("org.apache.commons:commons-math3:3.6.1")
    implementation("org.postgresql:postgresql")

    testImplementation(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("com.atlassian.oai:swagger-request-validator-core:3.0.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    "codegenImplementation"(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
    "codegenImplementation"("org.jooq:jooq-codegen")
    "codegenImplementation"("org.liquibase:liquibase-core")
    "codegenImplementation"("org.testcontainers:testcontainers-postgresql")
    "codegenImplementation"("org.postgresql:postgresql")
    "codegenImplementation"("org.slf4j:slf4j-simple")
}

// The contract comes first: api/openapi.yaml gives the Java interfaces here and the TypeScript types in web/.
openApiGenerate {
    generatorName = "spring"
    inputSpec = layout.projectDirectory.file("openapi.yaml")
    outputDir = layout.buildDirectory.dir("openapi")
    apiPackage = "dev.robinzhong.dot.api"
    modelPackage = "dev.robinzhong.dot.api.model"
    configOptions = mapOf(
        "interfaceOnly" to "true", "skipDefaultInterface" to "true", "useSpringBoot4" to "true",
        "useTags" to "true", "openApiNullable" to "false", "documentationProvider" to "none",
        "annotationLibrary" to "none", "hideGenerationTimestamp" to "true", "useJackson3" to "true",
    )
}
sourceSets.main {
    java.srcDir(layout.buildDirectory.dir("openapi/src/main/java"))
    java.srcDir("src/generated/java")
}
tasks.compileJava {
    dependsOn(tasks.openApiGenerate)
    options.compilerArgs.add("-parameters")
}

// Runs the Liquibase changelog in a throwaway Postgres and generates the jOOQ classes from it.
tasks.register<JavaExec>("generateJooq") {
    classpath = codegen.runtimeClasspath
    mainClass = "dev.robinzhong.dot.codegen.GenerateJooq"
    args("src/main/resources", "src/generated/java")
}

// Replays thousands of invented years with the same rules the dashboard uses.
tasks.register<JavaExec>("study") {
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "dev.robinzhong.dot.study.Study"
    args(providers.gradleProperty("replays").getOrElse("2000"), "../data/stays.csv.gz", "../data/study.json")
}

tasks.test {
    useJUnitPlatform()
    maxParallelForks = 1
    testLogging { events("failed"); showStandardStreams = false }
}
tasks.bootJar { archiveFileName = "app.jar" }
