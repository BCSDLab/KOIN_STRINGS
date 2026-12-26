// android.main.kts의 설정값. Android 전용 값(리소스 폴더, 포맷 문자, 경로 매핑)을 여기서 고친다.
// 언어, params 타입, 자리표시자 형식은 ../common/common.main.kts에 있다.
// (스크립트끼리는 서로의 타입을 이어받지 못해서, 여기서는 언어 코드와 타입 이름 문자열로 매핑한다.)

val PLATFORM = "android"
val FILE_NAME = "strings.xml"

// strings.xml을 만들 언어. 번역은 영어만 하므로 ko-KR, en-US만 만든다(웹 생성기와 같다).
// yaml에 다른 언어(ja-JP 등)가 있어도 읽기만 하고 Android 파일은 만들지 않는다.
val OUTPUT_LANGUAGES = listOf("ko-KR", "en-US")

// 언어 코드별 Android 리소스 폴더. 한국어가 기본(values)이다. common에 언어를 추가하면 여기도 추가한다.
fun resFolderFor(langCode: String): String = when (langCode) {
    "ko-KR" -> "values"
    "en-US" -> "values-en"
    "ja-JP" -> "values-ja"
    "zh-Hans" -> "values-b+zh+Hans"
    "mn-MN" -> "values-mn"
    "uz-Latn" -> "values-b+uz+Latn"
    "my-MM" -> "values-my"
    else -> throw IllegalStateException("$langCode: Android 리소스 폴더가 정해지지 않았습니다. config.main.kts의 resFolderFor에 추가하세요")
}

// params 타입 이름별 Android 포맷 문자. common에 타입을 추가하면 여기도 추가한다.
fun androidFormatFor(yamlName: String): String = when (yamlName) {
    "int" -> "d"
    "float" -> "f"
    "string" -> "s"
    else -> throw IllegalStateException("$yamlName: Android 포맷 문자가 정해지지 않았습니다. config.main.kts의 androidFormatFor에 추가하세요")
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

val RESOURCE_NAME = Regex("""[a-z][a-z0-9_]*""")
