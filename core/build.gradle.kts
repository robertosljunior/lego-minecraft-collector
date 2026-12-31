import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Domínio puro: sem Android, banco, arquivos ou rede. Nenhuma dependência de produção além da biblioteca padrão.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.serialization.json)
}

tasks.test {
    useJUnit()
    // Os testes leem os casos publicados em docs/validacao e, se existir, o pacote local em dados/.
    val raiz = rootProject.layout.projectDirectory
    systemProperty("projeto.raiz", raiz.asFile.absolutePath)
    inputs.dir(raiz.dir("docs/validacao")).withPropertyName("validacao").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(raiz.file("dados/catalogo-v1.json")).withPropertyName("pacoteLocal").withPathSensitivity(PathSensitivity.RELATIVE).optional()
    testLogging {
        events("failed", "skipped")
        showStandardStreams = true
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
