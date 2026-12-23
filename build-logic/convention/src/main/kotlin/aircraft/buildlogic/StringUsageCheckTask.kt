package aircraft.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Matches both reference forms used by Android resources and skips
 * platform strings such as `android.R.string.ok`.
 */
internal val stringReferencePattern =
    Regex("""(?:@string/|(?<!android\.)\b(?:R|[A-Za-z_][A-Za-z0-9_]*R)\.string\.)([A-Za-z0-9_]+)""")

/** Keys declared by a `strings.xml`, ignoring other value types in the same file. */
internal fun readStringKeys(stringsXml: File): Set<String> {
    val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(stringsXml)
    val nodes = document.getElementsByTagName("string")
    return (0 until nodes.length).mapNotNullTo(mutableSetOf()) { index ->
        nodes.item(index).attributes?.getNamedItem("name")?.nodeValue
    }
}

/** Keys referenced from source or resource files via `R.string.x` or `@string/x`. */
internal fun collectStringReferences(files: Collection<File>): Set<String> =
    files.flatMapTo(mutableSetOf()) { file ->
        stringReferencePattern.findAll(file.readText()).map { it.groupValues[1] }.toList()
    }

/**
 * Declared keys that nothing references. Sorted so the failure message is stable.
 */
internal fun findUnusedStringKeys(stringsXml: File, sources: Collection<File>): List<String> =
    (readStringKeys(stringsXml) - collectStringReferences(sources)).sorted()

abstract class StringUsageCheckTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val stringsXml: RegularFileProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val localeStrings: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @TaskAction
    fun verify() {
        val defaults = readStringKeys(stringsXml.get().asFile)
        val unused = (defaults - collectStringReferences(sources.files)).sorted()
        check(unused.isEmpty()) {
            "Strings declared but never referenced (remove them or use them):\n" +
                unused.joinToString("\n") { " - $it" }
        }
        val missing = localeStrings.files.flatMap { locale ->
            (defaults - readStringKeys(locale)).map { "${locale.parentFile.name}: $it" }
        }.sorted()
        check(missing.isEmpty()) { "Strings missing from locale files:\n" + missing.joinToString("\n") }
    }
}

/**
 * Registers a shared-string check for locale parity and references in shipped sources.
 */
fun Project.registerStringUsageCheck(taskName: String, sourceDirectories: List<String> = listOf("src")) {
    val checkTask = tasks.register(taskName, StringUsageCheckTask::class.java) {
        stringsXml.set(layout.projectDirectory.file("src/main/res/values/strings.xml"))
        localeStrings.from(fileTree("src/main/res") { include("values-*/strings.xml") })
        sourceDirectories.forEach { directory ->
            sources.from(fileTree(directory) {
                include("**/*.kt", "**/*.java", "**/*.xml")
                exclude("**/test/**", "**/androidTest/**", "**/res/values*/strings.xml")
            })
        }
    }
    tasks.configureEach { if (name.startsWith("lint")) dependsOn(checkTask) }
}
