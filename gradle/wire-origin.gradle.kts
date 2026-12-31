// Report only: where com.squareup.wire comes from in the DJI runtime graphs (docs/20-dependency-checks.md).
// A resolved Wire module and Wire classes packed inside another artifact need different fixes, and
// `dependencyInsight` only sees the first. Applied by app-v4 and app-v5.
import java.util.Properties
import java.util.zip.ZipFile
import org.gradle.api.artifacts.component.ModuleComponentIdentifier

val wireClasspaths = if (project.name == "app-v4") {
    listOf("djiDebugRuntimeClasspath", "djiReleaseRuntimeClasspath")
} else {
    listOf("debugRuntimeClasspath", "releaseRuntimeClasspath")
}

tasks.register("reportWireOrigin") {
    group = "verification"
    description = "Lists resolved com.squareup.wire modules and artifacts that contain Wire classes."
    doLast {
        wireClasspaths.forEach { name ->
            val incoming = configurations.getByName(name).incoming
            println("${project.path} $name")

            val modules = incoming.resolutionResult.allComponents.filter { it.moduleVersion?.group == "com.squareup.wire" }
            if (modules.isEmpty()) println("  resolved Wire modules: none")
            modules.forEach { component ->
                val parents = component.dependents.map { it.from.id.displayName }.distinct().sorted()
                println("  resolved Wire module: ${component.id.displayName}, required by ${parents.joinToString()}")
            }

            // External artifacts only, as class jars (an aar's classes.jar and libs), so no project is compiled.
            val artifacts = incoming.artifactView {
                attributes { attribute(Attribute.of("artifactType", String::class.java), "android-classes-jar") }
                componentFilter { it is ModuleComponentIdentifier }
            }.artifacts.artifacts
            check(artifacts.isNotEmpty()) { "$name: no class jars found, so the scan proves nothing" }

            var found = false
            artifacts.filter { it.file.isFile }.forEach { artifact ->
                ZipFile(artifact.file).use { zip ->
                    val entries = zip.entries().asSequence().toList()
                    val classes = entries.count { it.name.startsWith("com/squareup/wire/") && it.name.endsWith(".class") }
                    val versions = entries
                        .filter { it.name.startsWith("META-INF/maven/com.squareup.wire/") && it.name.endsWith("/pom.properties") }
                        .map { entry ->
                            val pom = Properties().apply { zip.getInputStream(entry).use { load(it) } }
                            "${pom.getProperty("artifactId")}:${pom.getProperty("version")}"
                        }
                    if (classes > 0 || versions.isNotEmpty()) {
                        found = true
                        println(
                            "  Wire classes: $classes in ${artifact.id.componentIdentifier.displayName} (${artifact.file.name}), " +
                                "embedded version metadata: ${versions.joinToString().ifEmpty { "none" }}",
                        )
                    }
                }
            }
            if (!found) println("  Wire classes: none under com/squareup/wire (renamed copies are not detected)")
        }
    }
}
