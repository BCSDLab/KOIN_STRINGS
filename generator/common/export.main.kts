@file:DependsOn("org.yaml:snakeyaml:2.3")
@file:Import("common.main.kts")

import org.yaml.snakeyaml.DumperOptions
import org.yaml.snakeyaml.Yaml

val options = DumperOptions().apply { defaultFlowStyle = DumperOptions.FlowStyle.BLOCK }
print(Yaml(options).dump(linkedMapOf(
    "languages" to Language.values().map { it.code },
    "sourceLanguage" to SOURCE_LANGUAGE.code,
    "paramTypes" to ParamType.values().map { it.yamlName },
    "platforms" to PLATFORMS,
    "metaFields" to META_FIELDS.toList(),
)))
