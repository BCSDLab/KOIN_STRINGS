// android.main.kts의 블랙박스 테스트. 생성기를 프로세스로 실행하고 종료 코드·출력·XML만 확인한다.
//
//   저장소 루트에서:  kotlin generator/android/test/android.test.main.kts
//
// kotlin 명령이 PATH에 없으면 KOTLIN_CMD 환경 변수로 지정한다.

import java.io.File
import java.nio.file.Files
import kotlin.system.exitProcess

val kotlinCmd = System.getenv("KOTLIN_CMD") ?: "kotlin"
val generator = File("generator/android/android.main.kts")
val fixtures = File("generator/android/test/fixtures")
val isWindows = System.getProperty("os.name").lowercase().contains("windows")

if (!generator.exists()) {
    System.err.println("${generator.path}를 찾을 수 없습니다. 저장소 루트에서 실행하세요.")
    exitProcess(2)
}

// outDir은 --android-out, storeDir은 --out이다.
class Result(val exit: Int, val out: String, val err: String, val outDir: File, val storeDir: File) {
    fun xml(folder: String): String = File(outDir, "$folder/strings.xml").takeIf { it.exists() }?.readText() ?: ""
    fun storeXml(area: String, folder: String): String =
        File(storeDir, "generated/android/$area/$folder/strings.xml").takeIf { it.exists() }?.readText() ?: ""
}

val tempDirs = mutableListOf<File>()

// fixtures 아래의 폴더나 yaml 파일을 --strings로 넘겨 생성기를 실행한다. 여러 개를 줄 수 있다.
fun run(vararg paths: String, android: Boolean = true): Result {
    val outDir = Files.createTempDirectory("android-out").toFile().also { tempDirs.add(it) }
    val storeDir = Files.createTempDirectory("store-out").toFile().also { tempDirs.add(it) }
    val stdout = File.createTempFile("stdout", ".txt").also { tempDirs.add(it) }
    val stderr = File.createTempFile("stderr", ".txt").also { tempDirs.add(it) }
    val stringsArgs = paths.flatMap { listOf("--strings", File(fixtures, it).path) }
    val outArgs = listOf("--out", storeDir.path) + if (android) listOf("--android-out", outDir.path) else emptyList()
    val cmd = (if (isWindows) listOf("cmd", "/c") else emptyList()) +
        listOf(kotlinCmd, generator.path) + stringsArgs + outArgs
    val pb = ProcessBuilder(cmd).redirectOutput(stdout).redirectError(stderr)
    pb.environment()["JAVA_OPTS"] = "-Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8"
    // Windows의 kotlinc.bat이 남기는 KOTLIN_OPTS를 물려받으면 이 테스트가 재귀로 다시 실행된다.
    pb.environment().remove("KOTLIN_OPTS")
    val exit = pb.start().waitFor()
    return Result(exit, stdout.readText(Charsets.UTF_8), stderr.readText(Charsets.UTF_8), outDir, storeDir)
}

val failures = mutableListOf<String>()

fun check(name: String, ok: Boolean, detail: () -> String = { "" }) {
    if (ok) {
        println("  통과  $name")
    } else {
        println("  실패  $name ${detail()}".trimEnd())
        failures.add(name)
    }
}

val languageFolders = listOf("values", "values-en")
val skippedLanguageFolders = listOf("values-ja", "values-b+zh+Hans", "values-mn", "values-b+uz+Latn", "values-my")

// 경로 매핑(config.main.kts의 resDirFor). article.yaml과 bus.yaml은 각자 모듈로 간다.
val articleRes = "feature/article/src/main/res"
val busRes = "feature/bus/src/main/res"

println("정상 입력 (fixtures/ok: article.yaml, bus.yaml)")
val ok = run("ok")
val ko = ok.xml("$articleRes/values")
val en = ok.xml("$articleRes/values-en")
val busKo = ok.xml("$busRes/values")

check("1. 종료 코드 0, 파일 2개·키 13개·언어 2개", ok.exit == 0 && "파일 2개, 키 13개, 언어 2개" in ok.out) { "exit=${ok.exit}\n${ok.out}\n${ok.err}" }

check("2. 언어 폴더 2개(ko, en)에만 strings.xml이 생기고 다른 언어 폴더는 만들지 않음",
    languageFolders.all { File(ok.outDir, "$articleRes/$it/strings.xml").exists() } &&
        skippedLanguageFolders.none { File(ok.outDir, "$articleRes/$it").exists() })

check("3. 한국어는 values, 영어는 values-en", """name="test__list__hello__title">안녕하세요</string>""" in ko &&
    """name="test__list__hello__title">Hello</string>""" in en)

check("4. 자리표시자는 params 순서(%2${'$'}s, %1${'$'}d)",
    "%2\$s님 %1\$d개" in ko && "%1\$d items for %2\$s" in en) { ko }

check("5. 자리표시자 타입은 int→%d, float→%f, string→%s",
    "%1\$d %2\$f %3\$s" in ko && "%3\$s: %1\$d, %2\$f" in en) { ko }

check("6. 이스케이프(' \" & < > 줄바꿈)", """it\'s \"a\" &amp; &lt;b&gt;\n끝""" in ko)

check("7. params가 있으면 %는 %%", """>%1${'$'}d%%</string>""" in ko)

check("8. params가 없으면 %는 그대로이고 formatted=false",
    """name="test__list__discount__label" formatted="false">50% 할인</string>""" in ko)

check("9. 줄 첫머리 @, ?는 이스케이프", """>\@home</string>""" in ko && """>\?도움</string>""" in ko)

check("10. platforms에 android가 없는 키는 빠지고 있는 키는 들어감",
    "test__list__iosonly__title" !in ko && "test__list__androidonly__title" in ko)

check("11. en-US 번역이 없으면 한국어로 채우고 경고함",
    """name="test__list__fallback__title">대체</string>""" in en &&
        "test__list__fallback__title: en-US 번역이 없어 한국어를 넣었습니다" in ok.err) { ok.err }

check("12. 키가 이름순", ko.indexOf("test__list__apple__title") in 0 until ko.indexOf("test__list__zebra__title"))

check("13. yaml마다 자기 모듈 경로에 따로 생기고 서로 섞이지 않음",
    languageFolders.all { File(ok.outDir, "$busRes/$it/strings.xml").exists() } &&
        """name="test__bus__other__title">기타</string>""" in busKo &&
        "test__bus__other__title" !in ko && "test__list__hello__title" !in busKo)

val onlyArticle = run("ok/article.yaml")
check("14. yaml 파일 하나만 지정하면 그 파일만 변환함",
    onlyArticle.exit == 0 && "파일 1개, 키 12개" in onlyArticle.out &&
        File(onlyArticle.outDir, "$articleRes/values/strings.xml").exists() &&
        !File(onlyArticle.outDir, busRes).exists()) { "exit=${onlyArticle.exit}\n${onlyArticle.out}\n${onlyArticle.err}" }

println("\n오류 입력")
// android=false는 경로 매핑 검사를 빼고 그 밖의 오류만 보려는 케이스에 쓴다. (fixture의 영역 이름이 resDirFor에 없다)
fun errorCase(label: String, fixture: String, vararg expected: String, android: Boolean = true) {
    val r = run(fixture, android = android)
    check(label, r.exit == 1 && expected.all { it in r.err }) { "exit=${r.exit}\n${r.err}" }
}
errorCase("15. 한 파일 안에서 같은 키가 두 번 나옴", "duplicate_in_file", "같은 파일 안에서 키가 중복", "test__list__dup__title", "one.yaml")

errorCase("16. 언어 간 자리표시자 불일치", "placeholder_mismatch", "test__list__count__label", "en-US", android = false)

errorCase("17. 잘못된 리소스 이름", "bad_name", "Bad-Key")

errorCase("18. yaml이 없는 폴더", "empty", "yaml 파일이 없습니다")

errorCase("19. params에 없는 자리표시자", "unknown_placeholder", "test__list__unknown__label", "ko-KR", android = false)

errorCase("20. 출력 경로가 정해지지 않은 yaml 이름", "unmapped", "misc.yaml", "출력 경로가 정해지지 않았습니다")

errorCase("21. 없는 경로나 yaml이 아닌 파일을 지정", "empty/.gitkeep", "yaml 파일이나 폴더로 읽을 수 없습니다")

errorCase("26. platforms가 목록이 아님(문자열)", "bad_platforms/string.yaml", "test__list__x__title", "platforms는")
errorCase("27. platforms가 비어 있음(null)", "bad_platforms/null.yaml", "test__list__x__title", "platforms는")
errorCase("28. platforms가 빈 목록", "bad_platforms/empty.yaml", "test__list__x__title", "platforms는")
errorCase("29. platforms 값의 대소문자 오류", "bad_platforms/case.yaml", "Android", "쓸 수 없는 값")
errorCase("30. platforms에 문자열이 아닌 값", "bad_platforms/nonstring.yaml", "쓸 수 없는 값")
errorCase("31. platforms에 같은 값이 두 번", "bad_platforms/dup.yaml", "두 번")

val iosBadName = run("ios_bad_name", android = false)
check("32. android가 없는 키는 Android 이름 규칙을 검사하지 않음",
    iosBadName.exit == 0 && "test__list__ok__title" in iosBadName.storeXml("strings", "values")) { "exit=${iosBadName.exit}\n${iosBadName.err}" }

val multi = run("multi_errors", android = false)
check("33. Android 전용 검사 오류를 모아서 한꺼번에 알리고 아무것도 쓰지 않음",
    multi.exit == 1 && "오류 3개" in multi.err && "Bad-One" in multi.err && "Bad_Two" in multi.err &&
        "test__list__x__title" in multi.err && !File(multi.storeDir, "generated").exists()) { "exit=${multi.exit}\n${multi.err}" }

println("\n이 저장소 보관용 출력 (--out)과 --android-out")
val storeOnly = run("ok", android = false)
val storeKo = storeOnly.storeXml("article", "values")
check("22. --android-out 없이 실행하면 generated/android/<영역>/values*/strings.xml만 생김",
    storeOnly.exit == 0 && languageFolders.all { File(storeOnly.storeDir, "generated/android/article/$it/strings.xml").exists() } &&
        languageFolders.all { File(storeOnly.storeDir, "generated/android/bus/$it/strings.xml").exists() } &&
        """name="test__list__hello__title">안녕하세요</string>""" in storeKo &&
        !File(storeOnly.storeDir, "feature").exists() &&
        storeOnly.outDir.list().isNullOrEmpty()) { "exit=${storeOnly.exit}\n${storeOnly.out}\n${storeOnly.err}" }

check("23. 보관용 출력과 --android-out 출력의 내용이 같음",
    ok.storeXml("article", "values") == ko && ok.storeXml("article", "values-en") == en && ok.storeXml("bus", "values") == busKo)

val storeUnmapped = run("unmapped", android = false)
check("24. 매핑에 없는 영역도 --android-out이 없으면 오류 없이 보관용으로 만들어짐",
    storeUnmapped.exit == 0 && storeUnmapped.storeXml("misc", "values").isNotEmpty()) { "exit=${storeUnmapped.exit}\n${storeUnmapped.err}" }

val mixed = run("ok", "unmapped")
check("25. --android-out에서 매핑 누락이 있으면 아무 것도 쓰지 않고 멈춤",
    mixed.exit == 1 && "misc.yaml" in mixed.err && "출력 경로가 정해지지 않았습니다" in mixed.err &&
        !File(mixed.storeDir, "generated").exists() && mixed.outDir.list().isNullOrEmpty()) { "exit=${mixed.exit}\n${mixed.err}" }

tempDirs.forEach { it.deleteRecursively() }

if (failures.isEmpty()) {
    println("\n전체 통과")
} else {
    println("\n실패 ${failures.size}개: ${failures.joinToString(", ")}")
    exitProcess(1)
}
