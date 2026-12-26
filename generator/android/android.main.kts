@file:DependsOn("org.yaml:snakeyaml:2.3")
@file:Import("../common/common.main.kts")
@file:Import("config.main.kts")

// strings의 yaml을 Android 언어별 strings.xml로 바꾼다. yaml마다 따로 만든다.
// 결과는 generated/android/<영역>/에 만든다.
//   --strings strings                                 strings/ 안의 yaml 전부
//   --strings strings/bus.yaml                        bus.yaml만
//   --strings strings --android-out ../KOIN_ANDROID   KOIN_ANDROID의 모듈 경로에도 생성

import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor
import org.yaml.snakeyaml.error.YAMLException
import java.io.File
import kotlin.system.exitProcess

class StringsException(message: String) : Exception(message)

class BuildResult(val outputs: Map<Language, String>, val warnings: List<String>, val keyCount: Int)

// paths의 yaml을 파일 이름(확장자 없이)별로 읽어 {이름: {키: 항목}}으로 돌려준다.
// 폴더면 그 안의 *.yaml 전부, 파일이면 그 파일만 읽는다. 파일은 합치지 않는다.
// 한 파일 안에서 같은 키가 두 번 나오면 오류로 낸다.
fun loadEntries(paths: List<File>): Map<String, Map<String, Map<String, Any?>>> {
    val files = paths.flatMap { path ->
        when {
            path.isDirectory -> path.listFiles { f -> f.isFile && f.extension == "yaml" }?.sortedBy { it.name }.orEmpty()
            path.isFile && path.extension == "yaml" -> listOf(path)
            else -> throw StringsException("${path.path}을(를) yaml 파일이나 폴더로 읽을 수 없습니다")
        }
    }
    if (files.isEmpty()) throw StringsException("${paths.joinToString { it.path }}에 yaml 파일이 없습니다")

    val result = linkedMapOf<String, Map<String, Map<String, Any?>>>()
    for (file in files) {
        val options = LoaderOptions().apply { isAllowDuplicateKeys = false }
        val data: Any? = try {
            Yaml(SafeConstructor(options)).load<Any?>(file.readText(Charsets.UTF_8))
        } catch (e: YAMLException) {
            val detail = e.message.orEmpty()
            val duplicated = Regex("""found duplicate key (.+)""").find(detail)?.groupValues?.get(1)?.trim()
            if (duplicated != null) {
                val line = Regex("""line (\d+)""").findAll(detail).lastOrNull()?.groupValues?.get(1)
                throw StringsException("${file.name}: 같은 파일 안에서 키가 중복됩니다: $duplicated" + (line?.let { " (${it}번째 줄)" } ?: ""))
            }
            throw StringsException("${file.name}: ${detail.lineSequence().firstOrNull() ?: "YAML 오류"}")
        }
        if (data !is Map<*, *>) throw StringsException("${file.name}: 최상위가 키 목록이 아닙니다")
        val entries = linkedMapOf<String, Map<String, Any?>>()
        for ((rawKey, rawEntry) in data) {
            val key = rawKey.toString()
            if (rawEntry !is Map<*, *>) throw StringsException("$key: 항목이 키-값 목록이 아닙니다")
            entries[key] = rawEntry.entries.associate { it.key.toString() to it.value }
        }
        if (file.nameWithoutExtension in result) throw StringsException("${file.name}: 같은 이름의 yaml이 두 번 지정됐습니다")
        result[file.nameWithoutExtension] = entries
    }
    return result
}

// 자리표시자가 아닌 글자를 Android 문자열 리소스용으로 이스케이프한다.
fun literal(text: String, hasArgs: Boolean): String {
    var s = text.replace("\\", "\\\\")
    s = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    s = s.replace("'", "\\'").replace("\"", "\\\"")
    s = s.replace("\n", "\\n").replace("\t", "\\t")
    if (hasArgs) s = s.replace("%", "%%")
    return s
}

// {이름} 자리표시자를 %1$s/%1$d로 바꾸고 이스케이프한다.
fun convert(key: String, text: String, params: Map<String, String>): String {
    val names = params.keys.toList()
    val out = StringBuilder()
    var last = 0
    for (m in PLACEHOLDER.findAll(text)) {
        out.append(literal(text.substring(last, m.range.first), params.isNotEmpty()))
        val name = m.groupValues[1]
        val kind = params[name] ?: throw StringsException("$key: {$name}가 params에 없습니다")
        val type = ParamType.fromYaml(kind)
            ?: throw StringsException("$key: params ${name}의 타입 ${kind}은(는) ${ParamType.values().joinToString(", ") { it.yamlName }}만 가능합니다")
        out.append("%${names.indexOf(name) + 1}\$${androidFormatFor(type.yamlName)}")
        last = m.range.last + 1
    }
    out.append(literal(text.substring(last), params.isNotEmpty()))
    val result = out.toString()
    return if (result.startsWith("@") || result.startsWith("?")) "\\" + result else result
}

fun placeholders(text: String): Set<String> =
    PLACEHOLDER.findAll(text).map { it.groupValues[1] }.toSet()

fun paramsOf(key: String, entry: Map<String, Any?>): Map<String, String> {
    val raw = entry["params"] ?: return emptyMap()
    if (raw !is Map<*, *>) throw StringsException("$key: params가 이름-타입 목록이 아닙니다")
    return raw.entries.associate { it.key.toString() to it.value.toString() }
}

// 이 항목이 Android용인지. platforms가 없으면 모든 플랫폼이다. platformsError를 통과한 항목에만 쓴다.
fun targetsAndroid(entry: Map<String, Any?>): Boolean =
    "platforms" !in entry || PLATFORM in (entry["platforms"] as List<*>)

// config.main.kts가 common의 언어와 params 타입을 모두 다루는지 확인한다.
fun configErrors(): List<String> =
    Language.values().mapNotNull { runCatching { resFolderFor(it.code) }.exceptionOrNull()?.message } +
        ParamType.values().mapNotNull { runCatching { androidFormatFor(it.yamlName) }.exceptionOrNull()?.message }

// 변환 전에 하는 Android 전용 검사. 오류를 모아서 돌려준다. 플랫폼 무관 검사는 check.main.kts가 맡는다.
//   - platforms 값 (생성기를 check 없이 돌려도 조용히 빠지지 않게 한다)
//   - Android에 쓸 키의 리소스 이름
//   - --android-out을 줬을 때 영역 이름의 KOIN_ANDROID 경로 매핑
fun checkAndroid(name: String, entries: Map<String, Map<String, Any?>>, needResDir: Boolean): List<String> {
    val errors = mutableListOf<String>()
    var targeted = 0
    for (key in entries.keys.sorted()) {
        val entry = entries.getValue(key)
        if ("platforms" in entry) {
            val error = platformsError(entry["platforms"])
            if (error != null) {
                errors.add("$name.yaml: $key: $error")
                continue
            }
        }
        if (!targetsAndroid(entry)) continue
        targeted++
        if (!RESOURCE_NAME.matches(key)) {
            errors.add("$name.yaml: $key: Android 리소스 이름은 소문자·숫자·밑줄만 쓰고 소문자로 시작해야 합니다")
        }
    }
    // Android에 쓸 키가 없으면 만들지 않으므로 경로도 필요 없다.
    if (needResDir && targeted > 0 && resDirFor(name) == null) {
        errors.add("$name.yaml: 출력 경로가 정해지지 않았습니다. config.main.kts의 resDirFor에 추가하세요")
    }
    return errors
}

// checkAndroid를 통과한 yaml 한 파일의 항목으로 언어별 xml 문자열, 경고, 만든 키 수를 돌려준다.
fun build(entries: Map<String, Map<String, Any?>>): BuildResult {
    val warnings = mutableListOf<String>()
    val keys = mutableListOf<String>()
    for (key in entries.keys.sorted()) {
        val entry = entries.getValue(key)
        if (!targetsAndroid(entry)) continue
        val ko = entry[SOURCE_LANGUAGE.code]
        if (ko !is String || ko.isBlank()) throw StringsException("$key: ${SOURCE_LANGUAGE.code}이 비어 있습니다")
        for (field in entry.keys) {
            if (Language.fromCode(field) == null && field !in META_FIELDS) throw StringsException("$key: 알 수 없는 항목 $field")
        }
        keys.add(key)
    }

    val outputs = linkedMapOf<Language, String>()
    for (lang in Language.values().filter { it.code in OUTPUT_LANGUAGES }) {
        val lines = mutableListOf(
            """<?xml version="1.0" encoding="utf-8"?>""",
            "<!-- 자동 생성 파일입니다. 직접 고치지 말고 KOIN_STRINGS의 strings/를 고치세요. -->",
            "<resources>",
        )
        for (key in keys) {
            val entry = entries.getValue(key)
            val params = paramsOf(key, entry)
            var text = entry[lang.code] as? String
            if (text == null || text.isBlank()) {
                text = entry[SOURCE_LANGUAGE.code] as String
                if (lang != SOURCE_LANGUAGE) warnings.add("$key: ${lang.code} 번역이 없어 한국어를 넣었습니다")
            }
            if (placeholders(text) != params.keys) {
                throw StringsException(
                    "$key: ${lang.code}의 자리표시자 ${placeholders(text).sorted()}와 params ${params.keys.sorted()}가 다릅니다",
                )
            }
            val attr = if (params.isEmpty() && "%" in text) """ formatted="false"""" else ""
            lines.add("""    <string name="$key"$attr>${convert(key, text, params)}</string>""")
        }
        lines.add("</resources>")
        outputs[lang] = lines.joinToString("\n") + "\n"
    }
    return BuildResult(outputs, warnings, keys.size)
}

fun write(outputs: Map<Language, String>, resDir: File) {
    for ((lang, xml) in outputs) {
        val folder = File(resDir, resFolderFor(lang.code))
        folder.mkdirs()
        File(folder, FILE_NAME).writeText(xml, Charsets.UTF_8)
    }
}

fun usage(): Nothing {
    System.err.println("사용법: --strings <폴더 또는 yaml 파일> (여러 번 가능) [--out <출력 루트>] [--android-out <KOIN_ANDROID 경로>]")
    exitProcess(2)
}

fun die(message: String): Nothing {
    System.err.println("오류: $message")
    exitProcess(1)
}

// ---- 실행 ----
val stringsPaths = mutableListOf<String>()
var outDir = "."
var androidOut: String? = null
var i = 0
while (i < args.size) {
    when (args[i]) {
        "--strings" -> stringsPaths.add(args.getOrNull(++i) ?: usage())
        "--out" -> outDir = args.getOrNull(++i) ?: usage()
        "--android-out" -> androidOut = args.getOrNull(++i) ?: usage()
        else -> usage()
    }
    i++
}

val files = try {
    loadEntries(stringsPaths.ifEmpty { listOf("strings") }.map { File(it) })
} catch (e: StringsException) {
    die(e.message ?: "")
}

// 1단계: Android 전용 검사를 모두 돌려 오류를 모아서 알린다. 하나라도 있으면 아무것도 쓰지 않고 멈춘다.
val checkErrors = configErrors() + files.flatMap { (name, entries) -> checkAndroid(name, entries, androidOut != null) }
if (checkErrors.isNotEmpty()) {
    System.err.println("오류 ${checkErrors.size}개")
    checkErrors.forEach { System.err.println("  - $it") }
    exitProcess(1)
}

// 2단계: 변환한다. 모든 파일을 먼저 변환하고, 문제가 없을 때만 쓴다. 중간에 오류가 나도 일부만 쓰이지 않는다.
class Plan(val name: String, val result: BuildResult, val androidDir: String?)

val planned = mutableListOf<Plan>()
for ((name, entries) in files) {
    val result = try {
        build(entries)
    } catch (e: StringsException) {
        die("$name.yaml: ${e.message}")
    }
    if (result.keyCount == 0) continue // Android에 쓸 키가 없으면 만들지 않는다
    planned.add(Plan(name, result, if (androidOut == null) null else resDirFor(name)))
}

var keyCount = 0
val warnings = mutableListOf<String>()
for (plan in planned) {
    write(plan.result.outputs, File(outDir, storeDirFor(plan.name)))
    if (androidOut != null && plan.androidDir != null) write(plan.result.outputs, File(androidOut, plan.androidDir))
    keyCount += plan.result.keyCount
    warnings += plan.result.warnings
}

println("파일 ${planned.size}개, 키 ${keyCount}개, 언어 ${OUTPUT_LANGUAGES.size}개를 ${File(outDir, STORE_ROOT).path}에 만들었습니다.")
if (androidOut != null) println("KOIN_ANDROID 모듈 경로에도 ${androidOut}에 만들었습니다.")
if (warnings.isNotEmpty()) {
    System.err.println("번역이 없어 한국어로 채운 항목 ${warnings.size}개")
    warnings.take(20).forEach { System.err.println("  - $it") }
    if (warnings.size > 20) System.err.println("  ... 외 ${warnings.size - 20}개")
}
