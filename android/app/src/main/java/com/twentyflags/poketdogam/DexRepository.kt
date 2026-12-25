package com.twentyflags.poketdogam

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import org.json.JSONObject

data class DexCandidate(
    val formId: String,
    val pokemonId: Int,
    val nameKo: String,
    val formName: String,
    val types: List<String>,
    val confidence: Double = 0.0,
    val ocrConfidence: Double? = null,
    val visualConfidence: Double? = null,
    val evidence: List<String> = emptyList(),
)

data class TypeMatchup(
    val type: String,
    val multiplier: Double,
)

data class EvolutionSummary(
    val fromName: String,
    val toName: String,
    val triggerValue: String?,
)

/** 한 종의 다른 모습. 검색은 종마다 한 줄이어도 상세 화면에서 이 목록을 보여 준다. */
data class FormSummary(
    val formId: String,
    val formName: String,
    val types: List<String>,
    val heightM: Double?,
    val weightKg: Double?,
    val stats: Map<String, Int> = emptyMap(),
)

data class DexDetail(
    val formId: String,
    val pokemonId: Int,
    val nameKo: String,
    val nameEn: String,
    val formName: String,
    val types: List<String>,
    val generation: Int,
    val recordStatus: String,
    val stats: Map<String, Int>,
    val weaknesses: List<TypeMatchup>,
    val evolutions: List<EvolutionSummary>,
    val heightM: Double? = null,
    val weightKg: Double? = null,
    val forms: List<FormSummary> = emptyList(),
    /** 이 포켓몬의 타입으로 공격할 때 효과가 큰 상대 타입. */
    val strongAgainst: List<String> = emptyList(),
    /** 분류, 습성, 사는 곳 같은 도감 글. 자료가 없으면 null이다. */
    val lore: DexLore? = null,
)

class DexRepository(private val context: Context) {
    private val assetIntegrity = AssetIntegrity(context)
    private val database: SQLiteDatabase by lazy {
        val directory = File(context.filesDir, "dex").apply { mkdirs() }
        val target = File(directory, "dex.sqlite")
        val expectedHash = assetIntegrity.expectedSha256("dex.sqlite")
        if (!assetIntegrity.fileMatches("dex.sqlite", target)) {
            val temporary = File(directory, ".dex.sqlite.tmp")
            context.assets.open("dex.sqlite").use { source ->
                FileOutputStream(temporary).use { output ->
                    source.copyTo(output)
                    output.fd.sync()
                }
            }
            check(assetIntegrity.sha256(temporary) == expectedHash) { "Bundled Dex checksum mismatch" }
            try {
                Files.move(
                    temporary.toPath(),
                    target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(
                    temporary.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
        }
        SQLiteDatabase.openDatabase(target.path, null, SQLiteDatabase.OPEN_READONLY)
    }

    fun match(rawText: String, limit: Int = 5): List<DexCandidate> {
        val normalized = normalize(rawText)
        if (normalized.isBlank()) return emptyList()
        val tokens = normalized.chunkedWindowCandidates().ifEmpty { listOf(normalized) }
        val placeholders = tokens.joinToString(",") { "?" }
        val sql = """
            select distinct f.form_id, f.pokemon_id, s.name_ko, f.form_name, f.type1, f.type2,
                case
                    when a.alias_norm = ? then 100
                    when instr(?, a.alias_norm) > 0 then 90
                    else 70
                end as score
            from name_aliases a
            join pokemon_forms f on f.form_id = a.form_id
            join pokemon_species s on s.pokemon_id = f.pokemon_id
            where a.alias_norm = ? or instr(?, a.alias_norm) > 0
                or a.alias_norm in ($placeholders)
            order by score desc, length(a.alias_norm) desc,
                case when f.form_name = 'base' then 0 else 1 end,
                f.pokemon_id, f.form_id
            limit ?
        """.trimIndent()
        val args = mutableListOf(normalized, normalized, normalized, normalized)
        args += tokens
        args += limit.toString()
        return database.rawQuery(sql, args.toTypedArray()).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val score = cursor.getInt(6) / 100.0
                    add(
                        DexCandidate(
                            formId = cursor.getString(0),
                            pokemonId = cursor.getInt(1),
                            nameKo = cursor.getString(2),
                            formName = cursor.getString(3),
                            types = listOfNotNull(cursor.getString(4), cursor.getString(5)),
                            confidence = score,
                            ocrConfidence = score,
                            evidence = listOf("OCR"),
                        )
                    )
                }
            }
        }
    }

    /** 이름 별칭마다 해당하는 모습(form) 목록. 기본 모습이 앞에 온다. */
    private val formsByAlias: Map<String, List<String>> by lazy {
        val sql = """
            select a.alias_norm, a.form_id
            from name_aliases a
            join pokemon_forms f on f.form_id = a.form_id
            order by case when f.form_name = 'base' then 0 else 1 end, f.pokemon_id, f.form_id
        """.trimIndent()
        database.rawQuery(sql, null).use { cursor ->
            buildMap<String, MutableSet<String>> {
                while (cursor.moveToNext()) {
                    getOrPut(cursor.getString(0)) { linkedSetOf() } += cursor.getString(1)
                }
            }.mapValues { it.value.toList() }
        }
    }

    /**
     * 카드 사진에서 읽은 글자로 후보를 찾는다. 한 글자를 잘못 읽은 이름도 후보에 넣는다.
     * 분명히 읽은 이름만 여러 모습을 보여 주고, 덜 확실한 이름은 기본 모습 하나만 보여 준다.
     */
    fun matchCard(rawText: String, limit: Int = 5): List<DexCandidate> =
        CardNameFinder.find(CardText.withoutEvolutionNote(rawText), formsByAlias.keys)
            .flatMap { hit ->
                val forms = formsByAlias.getValue(hit.alias)
                (if (hit.confidence >= 0.9) forms else forms.take(1)).map { it to hit.confidence }
            }
            .distinctBy { it.first }
            .take(limit)
            .mapNotNull { (formId, confidence) ->
                candidate(formId, confidence)?.copy(
                    ocrConfidence = confidence,
                    visualConfidence = null,
                    evidence = listOf("OCR"),
                )
            }

    /** 앱을 켤 때 도감 파일을 미리 확인하고 연다. IO 스레드에서 호출한다. */
    fun warmUp() {
        database.version
    }

    /**
     * 이름의 일부만 적어도 찾는다. 종마다 기본 모습 하나만 보여 준다.
     * 피카츄처럼 모습이 많은 종을 이름만으로 찾으면 예전에는 같은 번호가 여러 줄 나왔다.
     * 입력: 사용자가 적은 이름. 출력: 기본 모습 후보. limit는 종 개수다.
     */
    fun searchByName(rawText: String, limit: Int = 30): List<DexCandidate> {
        val query = normalize(rawText)
        if (query.isBlank()) return emptyList()
        val sql = """
            select f.form_id, f.pokemon_id, s.name_ko, f.form_name, f.type1, f.type2
            from pokemon_forms f
            join pokemon_species s on s.pokemon_id = f.pokemon_id
            where f.pokemon_id between 1 and 1025
                and f.form_name = 'base'
                and (instr(s.name_ko, ?) > 0 or instr(lower(s.name_en), ?) > 0)
            order by case when instr(s.name_ko, ?) = 1 or instr(lower(s.name_en), ?) = 1 then 0 else 1 end,
                f.pokemon_id, f.form_id
            limit ?
        """.trimIndent()
        val args = arrayOf(query, query, query, query, limit.toString())
        return database.rawQuery(sql, args).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        DexCandidate(
                            formId = cursor.getString(0),
                            pokemonId = cursor.getInt(1),
                            nameKo = cursor.getString(2),
                            formName = cursor.getString(3),
                            types = listOfNotNull(cursor.getString(4), cursor.getString(5)),
                        ),
                    )
                }
            }
        }
    }

    /** 한 세대의 포켓몬을 번호 순서로 돌려준다. 기본 모습이 없으면 첫 번째 모습을 쓴다. */
    fun speciesOf(generation: Int): List<SpeciesSummary> {
        val sql = """
            select f.pokemon_id, f.form_id, s.name_ko, f.type1
            from pokemon_forms f
            join pokemon_species s on s.pokemon_id = f.pokemon_id
            where s.generation = ? and f.pokemon_id between 1 and 1025
            order by f.pokemon_id, case when f.form_name = 'base' then 0 else 1 end, f.form_id
        """.trimIndent()
        return database.rawQuery(sql, arrayOf(generation.toString())).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        SpeciesSummary(
                            pokemonId = cursor.getInt(0),
                            formId = cursor.getString(1),
                            nameKo = cursor.getString(2),
                            type = cursor.getString(3),
                        ),
                    )
                }
            }
        }.distinctBy { it.pokemonId }
    }

    /** 전국도감 번호의 기본 모습을 후보로 만든다. */
    fun baseCandidate(pokemonId: Int, visualConfidence: Double): DexCandidate? {
        val formId = database.rawQuery(
            "select form_id from pokemon_forms where pokemon_id = ? and form_name = 'base' limit 1",
            arrayOf(pokemonId.toString()),
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        return formId?.let { candidate(it, visualConfidence) }
    }

    fun candidate(formId: String, visualConfidence: Double): DexCandidate? {
        val sql = """
            select f.form_id, f.pokemon_id, s.name_ko, f.form_name, f.type1, f.type2
            from pokemon_forms f
            join pokemon_species s on s.pokemon_id = f.pokemon_id
            where f.form_id = ?
        """.trimIndent()
        return database.rawQuery(sql, arrayOf(formId)).use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            DexCandidate(
                formId = cursor.getString(0),
                pokemonId = cursor.getInt(1),
                nameKo = cursor.getString(2),
                formName = cursor.getString(3),
                types = listOfNotNull(cursor.getString(4), cursor.getString(5)),
                confidence = visualConfidence,
                visualConfidence = visualConfidence,
                evidence = listOf("이미지"),
            )
        }
    }

    fun fuse(
        ocrCandidates: List<DexCandidate>,
        visualCandidates: List<DexCandidate>,
        limit: Int = 3,
    ): List<DexCandidate> {
        return CandidateRanker.fuse(ocrCandidates, visualCandidates, limit)
    }

    fun detail(formId: String): DexDetail? {
        val sql = """
            select f.form_id, f.pokemon_id, s.name_ko, s.name_en, f.form_name, f.type1, f.type2,
                s.generation, f.record_status, st.hp, st.attack, st.defense, st.sp_attack,
                st.sp_defense, st.speed, st.bst, f.height_m, f.weight_kg
            from pokemon_forms f
            join pokemon_species s on s.pokemon_id = f.pokemon_id
            left join pokemon_stats st on st.form_id = f.form_id
            where f.form_id = ?
        """.trimIndent()
        return database.rawQuery(sql, arrayOf(formId)).use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val types = listOfNotNull(cursor.getString(5), cursor.getString(6))
            val pokemonId = cursor.getInt(1)
            DexDetail(
                formId = cursor.getString(0),
                pokemonId = pokemonId,
                nameKo = cursor.getString(2),
                nameEn = cursor.getString(3),
                formName = cursor.getString(4),
                types = types,
                generation = cursor.getInt(7),
                recordStatus = cursor.getString(8),
                stats = mapOf(
                    "HP" to cursor.getInt(9),
                    "공격" to cursor.getInt(10),
                    "방어" to cursor.getInt(11),
                    "특수공격" to cursor.getInt(12),
                    "특수방어" to cursor.getInt(13),
                    "스피드" to cursor.getInt(14),
                    "합계" to cursor.getInt(15),
                ),
                weaknesses = typeMatchups(types).filter { it.multiplier > 1.0 },
                evolutions = evolutions(formId),
                heightM = if (cursor.isNull(16)) null else cursor.getDouble(16),
                weightKg = if (cursor.isNull(17)) null else cursor.getDouble(17),
                forms = formsOf(pokemonId),
                strongAgainst = strongAgainst(types),
                lore = lore(pokemonId),
            )
        }
    }

    /** 한 종의 도감 글을 읽는다. 자료가 없는 칸은 null로 둔다. */
    private fun lore(pokemonId: Int): DexLore? {
        val sql = """
            select genus, habit, place, food, fun_fact, color, gender_rate, rarity
            from pokemon_lore
            where pokemon_id = ?
        """.trimIndent()
        return database.rawQuery(sql, arrayOf(pokemonId.toString())).use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            fun text(column: Int) = if (cursor.isNull(column)) null else cursor.getString(column)
            DexLore(
                genus = cursor.getString(0),
                habit = text(1),
                place = text(2),
                food = text(3),
                funFact = text(4),
                color = cursor.getString(5),
                genderRate = cursor.getInt(6),
                rarity = text(7),
            )
        }
    }

    /** 한 종의 모습을 기본 모습부터 돌려준다. 도감 상세에서 거다이맥스·지역 모습을 보여 줄 때 쓴다. */
    fun formsOf(pokemonId: Int): List<FormSummary> {
        val sql = """
            select f.form_id, f.form_name, f.type1, f.type2, f.height_m, f.weight_kg,
                st.hp, st.attack, st.defense, st.sp_attack, st.sp_defense, st.speed, st.bst
            from pokemon_forms f
            left join pokemon_stats st on st.form_id = f.form_id
            where f.pokemon_id = ?
            order by case when f.form_name = 'base' then 0 else 1 end, f.form_name
        """.trimIndent()
        return database.rawQuery(sql, arrayOf(pokemonId.toString())).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        FormSummary(
                            formId = cursor.getString(0),
                            formName = cursor.getString(1),
                            types = listOfNotNull(cursor.getString(2), cursor.getString(3)),
                            heightM = if (cursor.isNull(4)) null else cursor.getDouble(4),
                            weightKg = if (cursor.isNull(5)) null else cursor.getDouble(5),
                            stats = if (cursor.isNull(6)) {
                                emptyMap()
                            } else {
                                mapOf(
                                    "HP" to cursor.getInt(6),
                                    "공격" to cursor.getInt(7),
                                    "방어" to cursor.getInt(8),
                                    "특수공격" to cursor.getInt(9),
                                    "특수방어" to cursor.getInt(10),
                                    "스피드" to cursor.getInt(11),
                                    "합계" to cursor.getInt(12),
                                )
                            },
                        ),
                    )
                }
            }
        }
    }

    /** 모든 종의 한국어 이름. 잘못 들은 이름을 고칠 때 쓴다. */
    fun speciesNames(): List<String> =
        database.rawQuery("select name_ko from pokemon_species where pokemon_id between 1 and 1025 order by pokemon_id", null)
            .use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }

    /**
     * 대화에 나온 이름으로 기본 모습의 상세를 찾는다. 이름이 정확히 같은 종만 찾으며 [names] 순서를 지킨다.
     */
    fun detailsByName(names: List<String>): List<DexDetail> {
        if (names.isEmpty()) return emptyList()
        val sql = """
            select s.name_ko, f.form_id
            from pokemon_species s
            join pokemon_forms f on f.pokemon_id = s.pokemon_id and f.form_name = 'base'
            where s.pokemon_id between 1 and 1025 and s.name_ko in (${names.joinToString(",") { "?" }})
        """.trimIndent()
        val found = database.rawQuery(sql, names.toTypedArray()).use { cursor ->
            buildMap { while (cursor.moveToNext()) put(cursor.getString(0), cursor.getString(1)) }
        }
        return names.distinct().mapNotNull { found[it] }.mapNotNull(::detail)
    }

    private fun strongAgainst(attackTypes: List<String>): List<String> = attackTypes.flatMap { attackType ->
        database.rawQuery(
            "select defense_type from type_chart where attack_type = ? and multiplier > 1 order by defense_type",
            arrayOf(attackType),
        ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }
    }.distinct()

    private fun typeMatchups(defenseTypes: List<String>): List<TypeMatchup> {
        if (defenseTypes.isEmpty()) return emptyList()
        val multipliers = mutableMapOf<String, Double>()
        defenseTypes.forEach { defenseType ->
            database.rawQuery(
                "select attack_type, multiplier from type_chart where defense_type = ?",
                arrayOf(defenseType),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val attackType = cursor.getString(0)
                    multipliers[attackType] =
                        (multipliers[attackType] ?: 1.0) * cursor.getDouble(1)
                }
            }
        }
        return multipliers
            .map { TypeMatchup(it.key, it.value) }
            .sortedWith(compareByDescending<TypeMatchup> { it.multiplier }.thenBy { it.type })
    }

    private fun evolutions(formId: String): List<EvolutionSummary> {
        val sql = """
            select source_species.name_ko, target_species.name_ko, e.trigger_value, e.condition_json
            from evolution_rules e
            join pokemon_forms source_form on source_form.form_id = e.from_form_id
            join pokemon_species source_species on source_species.pokemon_id = source_form.pokemon_id
            join pokemon_forms target_form on target_form.form_id = e.to_form_id
            join pokemon_species target_species on target_species.pokemon_id = target_form.pokemon_id
            where e.from_form_id = ? or e.to_form_id = ?
            order by source_species.pokemon_id, target_species.pokemon_id
        """.trimIndent()
        return database.rawQuery(sql, arrayOf(formId, formId)).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        EvolutionSummary(
                            fromName = cursor.getString(0),
                            toName = cursor.getString(1),
                            triggerValue = evolutionCondition(
                                cursor.getString(2),
                                cursor.getString(3),
                            ),
                        )
                    )
                }
            }
        }
    }

    private fun evolutionCondition(triggerValue: String?, conditionJson: String?): String {
        val condition = runCatching { JSONObject(conditionJson ?: "{}") }.getOrDefault(JSONObject())
        val parts = buildList {
            condition.optString("region").takeIf { it.isNotBlank() }?.let {
                add("${regionLabels[it] ?: it.replace('-', ' ')} 지역")
            }
            condition.optString("item").takeIf { it.isNotBlank() }?.let {
                add("${itemLabels[it] ?: it.replace('-', ' ')} 사용")
            }
            condition.optString("held_item").takeIf { it.isNotBlank() }?.let {
                add("${itemLabels[it] ?: it.replace('-', ' ')} 지니기")
            }
            condition.optInt("min_level").takeIf { it > 0 }?.let { add("레벨 $it 이상") }
            condition.optInt("min_happiness").takeIf { it > 0 }?.let { add("친밀도 $it 이상") }
        }
        if (parts.isNotEmpty()) return parts.take(3).joinToString(", ")
        return when (triggerValue) {
            "level-up" -> "레벨업"
            "trade" -> "통신교환"
            "use-item" -> "진화 도구 사용"
            in itemLabels -> "${itemLabels[triggerValue]} 사용"
            else -> triggerValue?.replace('-', ' ').orEmpty()
        }
    }

    private fun normalize(value: String): String =
        CardNameFinder.normalize(value)

    private fun String.chunkedWindowCandidates(): List<String> =
        (2..minOf(length, 12))
            .flatMap { size -> windowed(size) }
            .distinct()
            .take(120)
}

private val itemLabels = mapOf(
    "thunder-stone" to "천둥의돌",
    "fire-stone" to "불꽃의돌",
    "water-stone" to "물의돌",
    "leaf-stone" to "리프의돌",
    "moon-stone" to "달의돌",
    "sun-stone" to "태양의돌",
    "shiny-stone" to "빛의돌",
    "dusk-stone" to "어둠의돌",
    "dawn-stone" to "각성의돌",
    "ice-stone" to "얼음의돌",
    "kings-rock" to "왕의징표석",
    "metal-coat" to "금속코트",
)

private val regionLabels = mapOf(
    "alola" to "알로라",
    "galar" to "가라르",
    "hisui" to "히스이",
    "paldea" to "팔데아",
)
