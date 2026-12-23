@file:DependsOn("org.yaml:snakeyaml:2.3")
@file:Import("../common/common.main.kts")

// strings/*.yaml이 규칙에 맞는지 검사한다. 플랫폼과 상관없이 모든 키를 본다.
//
//   kotlin generator/check/check.main.kts --strings strings
//   kotlin generator/check/check.main.kts --strings strings/article.yaml --strings strings/bus.yaml
//   (--strings는 폴더 또는 yaml 파일이고 여러 번 쓸 수 있다. 지정한 파일만 검사한다)
//
// 검사 항목
//   1. 같은 파일 안에서 키가 두 번 나오지 않는다
//   2. ko-KR이 비어 있지 않다
//   3. params의 타입이 int, float, string 중 하나다
//   4. 모든 언어의 {자리표시자}가 params와 같다
//   5. platforms가 있으면 web, ios, android 중 하나 이상을 담은 목록이다
// 오류가 있으면 모두 모아서 출력하고 종료 코드 1로 끝난다.

import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor
import org.yaml.snakeyaml.error.YAMLException
import java.io.File
import kotlin.system.exitProcess

fun usage(): Nothing {
    System.err.println("사용법: --strings <폴더 또는 yaml 파일> (여러 번 가능)")
    exitProcess(2)
}

val stringsPaths = mutableListOf<String>()
var i = 0
while (i < args.size) {
    when (args[i]) {
        "--strings" -> stringsPaths.add(args.getOrNull(++i) ?: usage())
        else -> usage()
    }
    i++
}

val errors = mutableListOf<String>()
var fileCount = 0
var keyCount = 0

val paths = stringsPaths.ifEmpty { listOf("strings") }.map { File(it) }
val files = paths.flatMap { path ->
    when {
        path.isDirectory -> path.listFiles { f -> f.isFile && f.extension == "yaml" }?.sortedBy { it.name }.orEmpty()
        path.isFile && path.extension == "yaml" -> listOf(path)
        else -> {
            System.err.println("오류: ${path.path}을(를) yaml 파일이나 폴더로 읽을 수 없습니다")
            exitProcess(1)
        }
    }
}
if (files.isEmpty()) {
    println("검사할 yaml이 없습니다: ${paths.joinToString { it.path }}")
    exitProcess(0)
}

for (file in files) {
    fileCount++
    val options = LoaderOptions().apply { isAllowDuplicateKeys = false }
    val data: Any? = try {
        Yaml(SafeConstructor(options)).load<Any?>(file.readText(Charsets.UTF_8))
    } catch (e: YAMLException) {
        val detail = e.message.orEmpty()
        val duplicated = Regex("""found duplicate key (.+)""").find(detail)?.groupValues?.get(1)?.trim()
        if (duplicated != null) {
            val line = Regex("""line (\d+)""").findAll(detail).lastOrNull()?.groupValues?.get(1)
            errors.add("${file.name}: 같은 파일 안에서 키가 중복됩니다: $duplicated" + (line?.let { " (${it}번째 줄)" } ?: ""))
        } else {
            errors.add("${file.name}: YAML을 읽을 수 없습니다: ${detail.lineSequence().firstOrNull() ?: ""}")
        }
        continue
    }
    if (data !is Map<*, *>) {
        errors.add("${file.name}: 최상위가 키 목록이 아닙니다")
        continue
    }

    for ((rawKey, rawEntry) in data) {
        val key = rawKey.toString()
        keyCount++
        val where = "${file.name}: $key"
        if (rawEntry !is Map<*, *>) {
            errors.add("$where: 항목이 키-값 목록이 아닙니다")
            continue
        }
        val entry = rawEntry.entries.associate { it.key.toString() to it.value }

        // 2. ko-KR
        val ko = entry[SOURCE_LANGUAGE.code]
        if (ko !is String || ko.isBlank()) {
            errors.add("$where: ${SOURCE_LANGUAGE.code}이 비어 있습니다")
            continue
        }

        // 5. platforms 값
        if ("platforms" in entry) {
            platformsError(entry["platforms"])?.let { errors.add("$where: $it") }
        }

        // 3. params 타입
        val rawParams = entry["params"]
        val params = mutableMapOf<String, String>()
        if (rawParams != null) {
            if (rawParams !is Map<*, *>) {
                errors.add("$where: params가 이름-타입 목록이 아닙니다")
                continue
            }
            for ((name, type) in rawParams) {
                params[name.toString()] = type.toString()
                if (ParamType.fromYaml(type.toString()) == null) {
                    errors.add("$where: params ${name}의 타입 ${type}은(는) ${ParamType.values().joinToString(", ") { it.yamlName }}만 가능합니다")
                }
            }
        }

        // 4. 언어별 자리표시자
        for (lang in Language.values()) {
            val text = entry[lang.code] as? String
            if (text == null || text.isBlank()) continue // 번역이 없으면 한국어를 쓰므로 검사하지 않는다
            val used = PLACEHOLDER.findAll(text).map { it.groupValues[1] }.toSet()
            if (used != params.keys) {
                errors.add("$where: ${lang.code}의 자리표시자 ${used.sorted()}와 params ${params.keys.sorted()}가 다릅니다")
            }
        }
    }
}

if (errors.isEmpty()) {
    println("통과: 파일 ${fileCount}개, 키 ${keyCount}개")
} else {
    System.err.println("오류 ${errors.size}개 (파일 ${fileCount}개, 키 ${keyCount}개)")
    errors.forEach { System.err.println("  - $it") }
    exitProcess(1)
}
