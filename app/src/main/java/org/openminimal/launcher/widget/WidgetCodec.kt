package org.openminimal.launcher.widget

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.openminimal.launcher.data.RestoredWidgetSetup
import org.openminimal.launcher.data.WidgetBackupMetadata
import org.openminimal.launcher.data.WidgetPlacementAction

/**
 * Plain-text persistence format for widget records. Fields are tab separated, records newline
 * separated, so it needs no JSON library and stays testable on the JVM. Decoding is lenient: a
 * malformed record is skipped rather than failing the whole list, because losing one widget is
 * better than losing all of them.
 *
 * Provider strings are `ComponentName.flattenToString()` values, which can never contain a tab or newline.
 * Restored-widget setup records carry human-readable labels and structured metadata, so they use versioned
 * JSON via `org.json` with the same lenient per-entry decoding.
 */
internal object WidgetCodec {
    private const val FIELD = '\t'
    private const val RECORD = '\n'
    const val RESTORED_SETUP_VERSION = 1

    fun encodePlacements(placements: List<WidgetPlacement>): String =
        placements.joinToString(RECORD.toString()) {
            listOf(it.appWidgetId, it.provider, it.rect.x, it.rect.y, it.rect.spanX, it.rect.spanY, it.rect.page)
                .joinToString(FIELD.toString())
        }

    fun decodePlacements(value: String?): List<WidgetPlacement> {
        if (value.isNullOrEmpty()) return emptyList()
        val seen = HashSet<Int>()
        return value.split(RECORD).mapNotNull { line ->
            val f = line.split(FIELD)
            // Six fields is the format from before home pages: everything lived on page 0.
            if (f.size != 6 && f.size != 7) return@mapNotNull null
            val id = f[0].toIntOrNull() ?: return@mapNotNull null
            val x = f[2].toIntOrNull() ?: return@mapNotNull null
            val y = f[3].toIntOrNull() ?: return@mapNotNull null
            val sx = f[4].toIntOrNull() ?: return@mapNotNull null
            val sy = f[5].toIntOrNull() ?: return@mapNotNull null
            val page = if (f.size == 7) f[6].toIntOrNull() ?: return@mapNotNull null else 0
            if (f[1].isEmpty() || x < 0 || y < 0 || sx < 1 || sy < 1 || page !in 0 until WidgetGrid.MAX_PAGES || !seen.add(id)) {
                return@mapNotNull null
            }
            WidgetPlacement(id, f[1], CellRect(x, y, sx, sy, page))
        }
    }

    fun encodePending(p: PendingWidget): String = listOf(
        p.operation.name, p.appWidgetId, p.provider, p.stage.name, p.ownsId,
        p.target.x, p.target.y, p.target.spanX, p.target.spanY, p.columns, p.keepOnConfigureCancel,
        p.target.page, p.rows,
    ).plus(listOfNotNull(p.restoreEntryId)).joinToString(FIELD.toString())

    fun decodePending(value: String?): PendingWidget? {
        if (value.isNullOrEmpty()) return null
        val f = value.split(FIELD)
        // Eleven fields is the format from before home pages: page 0 and an unbounded page height.
        if (f.size != 11 && f.size !in 13..14) return null
        val operation = WidgetOperation.entries.firstOrNull { it.name == f[0] } ?: return null
        val id = f[1].toIntOrNull() ?: return null
        val stage = WidgetStage.entries.firstOrNull { it.name == f[3] } ?: return null
        val x = f[5].toIntOrNull() ?: return null
        val y = f[6].toIntOrNull() ?: return null
        val sx = f[7].toIntOrNull() ?: return null
        val sy = f[8].toIntOrNull() ?: return null
        val columns = f[9].toIntOrNull() ?: return null
        val page = if (f.size >= 13) f[11].toIntOrNull() ?: return null else 0
        val rows = if (f.size >= 13) f[12].toIntOrNull() ?: return null else WidgetGrid.MAX_ROWS
        if (f[2].isEmpty() || x < 0 || y < 0 || sx < 1 || sy < 1 || columns < 1 || rows < 1 ||
            page !in 0 until WidgetGrid.MAX_PAGES
        ) {
            return null
        }
        return PendingWidget(
            operation = operation,
            appWidgetId = id,
            provider = f[2],
            stage = stage,
            ownsId = f[4].toBooleanStrictOrNull() ?: return null,
            target = CellRect(x, y, sx, sy, page),
            columns = columns,
            rows = rows,
            keepOnConfigureCancel = f[10].toBooleanStrictOrNull() ?: return null,
            restoreEntryId = f.getOrNull(13)?.toIntOrNull()?.takeIf { it > 0 },
        )
    }

    fun encodeIds(ids: Set<Int>): String = ids.sorted().joinToString(RECORD.toString())

    fun decodeIds(value: String?): Set<Int> =
        value?.split(RECORD)?.mapNotNull { it.toIntOrNull() }?.toSet().orEmpty()

    fun encodeRestoredSetup(setup: RestoredWidgetSetup): String {
        val root = JSONObject()
        root.put("version", RESTORED_SETUP_VERSION)
        val actions = JSONArray()
        setup.actions.forEachIndexed { index, action ->
            val widget = action.widget
            val obj = JSONObject()
            obj.put("entryId", setup.entryId(index))
            obj.put("provider", widget.provider)
            obj.put("x", widget.x)
            obj.put("y", widget.y)
            obj.put("spanX", widget.spanX)
            obj.put("spanY", widget.spanY)
            obj.put("page", widget.page)
            if (!widget.label.isNullOrEmpty()) obj.put("label", widget.label)
            if (action.canMoveExisting) obj.put("canMoveExisting", true)
            actions.put(obj)
        }
        root.put("actions", actions)
        if (setup.builtInMissed > 0) root.put("builtInMissed", setup.builtInMissed)
        if (setup.baseline.isNotEmpty()) {
            val baseline = JSONArray()
            setup.baseline.entries
                .sortedWith(compareBy<Map.Entry<Pair<String, Boolean>, Int>> { it.key.first }.thenBy { it.key.second })
                .forEach { (key, count) ->
                    if (count > 0) {
                        val obj = JSONObject()
                        obj.put("provider", key.first)
                        obj.put("vertical", key.second)
                        obj.put("count", count)
                        baseline.put(obj)
                    }
                }
            if (baseline.length() > 0) root.put("baseline", baseline)
        }
        return root.toString()
    }

    fun decodeRestoredSetup(value: String?): RestoredWidgetSetup {
        if (value.isNullOrBlank()) return RestoredWidgetSetup()
        val root = try {
            JSONObject(value)
        } catch (_: JSONException) {
            return RestoredWidgetSetup()
        }
        if (root.optInt("version", -1) != RESTORED_SETUP_VERSION) return RestoredWidgetSetup()
        // Absent in sets written before the count was stored: no note, as before.
        val builtInMissed = root.optInt("builtInMissed", 0).coerceAtLeast(0)
        val actionsArray = root.optJSONArray("actions") ?: return RestoredWidgetSetup()
        val actions = ArrayList<WidgetPlacementAction>(actionsArray.length())
        val rawIds = ArrayList<Int?>(actionsArray.length())
        for (i in 0 until actionsArray.length()) {
            val obj = actionsArray.optJSONObject(i) ?: continue
            val provider = obj.optString("provider", "").takeIf { it.isNotEmpty() } ?: continue
            val x = obj.optInt("x", -1)
            val y = obj.optInt("y", -1)
            val spanX = obj.optInt("spanX", -1)
            val spanY = obj.optInt("spanY", -1)
            val page = obj.optInt("page", 0)
            if (x < 0 || y < 0 || spanX < 1 || spanY < 1 || page !in 0 until WidgetGrid.MAX_PAGES) continue
            val label = if (obj.isNull("label")) null else obj.optString("label", "").takeIf { it.isNotEmpty() }
            val canMoveExisting = obj.optBoolean("canMoveExisting", false)
            val entryId = obj.optInt("entryId", -1).takeIf { it > 0 }
            actions += WidgetPlacementAction(
                widget = WidgetBackupMetadata(provider, x, y, spanX, spanY, page, label),
                canMoveExisting = canMoveExisting,
            )
            rawIds += entryId
        }
        if (actions.isEmpty()) return RestoredWidgetSetup(builtInMissed = builtInMissed)

        val usedIds = HashSet<Int>()
        var nextId = (rawIds.filterNotNull().maxOrNull() ?: 0) + 1
        val entryIds = rawIds.map { raw ->
            if (raw != null && usedIds.add(raw)) raw
            else {
                while (!usedIds.add(nextId)) nextId++
                nextId++
            }
        }

        val remainingKeys = actions.mapTo(HashSet()) { it.widget.provider to it.widget.isVertical }
        val baseline = LinkedHashMap<Pair<String, Boolean>, Int>()
        val baselineArray = root.optJSONArray("baseline")
        if (baselineArray != null) {
            for (i in 0 until baselineArray.length()) {
                val obj = baselineArray.optJSONObject(i) ?: continue
                val provider = obj.optString("provider", "").takeIf { it.isNotEmpty() } ?: continue
                val vertical = obj.optBoolean("vertical", false)
                val count = obj.optInt("count", 0)
                val key = provider to vertical
                if (count > 0 && key in remainingKeys) baseline[key] = count
            }
        }
        return RestoredWidgetSetup(actions = actions, baseline = baseline, entryIds = entryIds, builtInMissed = builtInMissed)
    }
}
