// android.main.kts의 설정값. 언어, 파라미터 타입, 경로 매핑을 여기서 고친다.

val PLATFORM = "android"
val FILE_NAME = "strings.xml"

// 언어 코드와 Android 리소스 폴더. 한국어가 기본(values)이다.
enum class Language(val code: String, val resFolder: String) {
    KO("ko-KR", "values"),
    EN("en-US", "values-en"),
    JA("ja-JP", "values-ja"),
    ZH("zh-Hans", "values-b+zh+Hans"),
    MN("mn-MN", "values-mn"),
    UZ("uz-Latn", "values-b+uz+Latn"),
    MY("my-MM", "values-my");

    companion object {
        fun fromCode(code: String): Language? = values().firstOrNull { it.code == code }
    }
}

// 번역이 없을 때 대신 쓰는 원본 언어
val SOURCE_LANGUAGE = Language.KO

// params의 타입 이름과 Android 포맷 문자
enum class ParamType(val yamlName: String, val androidFormat: String) {
    INT("int", "d"),
    FLOAT("float", "f"),
    STRING("string", "s");

    companion object {
        fun fromYaml(name: String): ParamType? = values().firstOrNull { it.yamlName == name }
    }
}

val STORE_ROOT = "generated/android"
fun storeDirFor(name: String): String = "$STORE_ROOT/$name"

// yaml 파일 이름(영역)에 따라 --android-out 아래의 res 폴더를 정한다. --android-out은 KOIN_ANDROID 저장소 루트를 가리킨다고 가정한다.
// 영역 이름은 glossary.md의 영역, 모듈은 KOIN_ANDROID의 settings.gradle 기준이다. 매핑에 없으면 null이고, 생성기가 오류로 멈춘다.
fun resDirFor(name: String): String? = when (name) {
    "common" -> "core/src/main/res"
    "auth" -> "feature/user/src/main/res"
    "article" -> "feature/article/src/main/res"
    "lostitem" -> "feature/lostandfound/src/main/res"
    "dining" -> "feature/dining/src/main/res"
    "store" -> "feature/store/src/main/res"
    "bus" -> "feature/bus/src/main/res"
    "callvan" -> "feature/callvan/src/main/res"
    "club" -> "feature/club/src/main/res"
    "recruitment" -> "feature/recruitment/src/main/res"
    "timetable" -> "feature/timetable/src/main/res"
    "room" -> "feature/land/src/main/res"
    "campus" -> "feature/department/src/main/res"
    "home" -> "feature/home/src/main/res"
    "chat" -> "feature/chat/src/main/res"
    "notification" -> "feature/notification/src/main/res"
    else -> null
}

val PLACEHOLDER = Regex("""\{(\w+)\}""")
val RESOURCE_NAME = Regex("""[a-z][a-z0-9_]*""")
val META_FIELDS = setOf("params", "desc", "platforms")
