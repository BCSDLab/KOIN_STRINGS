// 플랫폼과 상관없는 yaml 규칙. 언어, params 타입, 자리표시자 형식을 여기서 고친다.
// 플랫폼별 값(폴더 이름, 포맷 문자, 경로)은 각 플랫폼의 config.main.kts에서 정한다.

// strings/*.yaml에서 쓰는 언어 코드
enum class Language(val code: String) {
    KO("ko-KR"),
    EN("en-US"),
    JA("ja-JP"),
    ZH("zh-Hans"),
    MN("mn-MN"),
    UZ("uz-Latn"),
    MY("my-MM");

    companion object {
        fun fromCode(code: String): Language? = values().firstOrNull { it.code == code }
    }
}

// 번역이 없을 때 대신 쓰는 원본 언어
val SOURCE_LANGUAGE = Language.KO

// params에 쓸 수 있는 타입 이름
enum class ParamType(val yamlName: String) {
    INT("int"),
    FLOAT("float"),
    STRING("string");

    companion object {
        fun fromYaml(name: String): ParamType? = values().firstOrNull { it.yamlName == name }
    }
}

val PLACEHOLDER = Regex("""\{(\w+)\}""")

// platforms에 쓸 수 있는 플랫폼 이름
val PLATFORMS = listOf("web", "ios", "android")

// platforms 값이 올바르면 null, 아니면 오류 사유를 돌려준다. platforms 키가 없는 경우는 호출하기 전에 걸러 낸다.
fun platformsError(value: Any?): String? {
    val allowed = PLATFORMS.joinToString(", ")
    if (value !is List<*> || value.isEmpty()) return "platforms는 [$allowed] 중 하나 이상을 담은 목록이어야 합니다 (현재: $value)"
    val invalid = value.filter { it !is String || it !in PLATFORMS }
    if (invalid.isNotEmpty()) return "platforms에 쓸 수 없는 값이 있습니다: $invalid ($allowed 만 가능합니다)"
    if (value.toSet().size != value.size) return "platforms에 같은 값이 두 번 있습니다: $value"
    return null
}

// 항목에 언어 코드 말고 쓸 수 있는 필드
val META_FIELDS = setOf("params", "desc", "platforms")
