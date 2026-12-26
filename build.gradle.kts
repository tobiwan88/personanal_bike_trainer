plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
}

val ktlint: Configuration by configurations.creating

dependencies {
    ktlint(libs.ktlint.cli) {
        attributes { attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL)) }
    }
}

/** The rules are in .editorconfig. */
fun ktlintTask(name: String, vararg options: String) = tasks.register<JavaExec>(name) {
    classpath = ktlint
    mainClass = "com.pinterest.ktlint.Main"
    args(*options, "**/*.kt", "**/*.kts", "!**/build/**")
}

ktlintTask("ktlintCheck")
ktlintTask("ktlintFormat", "--format")
