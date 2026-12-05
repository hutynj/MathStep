package com.example.model

import org.json.JSONArray
import org.json.JSONObject

enum class AngleUnit(val shortLabel: String) {
    DEG("DEG"),
    RAD("RAD");

    companion object {
        fun fromRaw(raw: String?): AngleUnit =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DEG
    }
}

data class MathStep(
    val stepNumber: Int,
    val title: String,
    val ruleApplied: String,
    val explanation: String,
    val mathLatex: String,
    val simplificationNote: String? = null
)

data class GraphFunction(
    val expr: String,
    val latex: String,
    val label: String,
    val colorHex: String
)

enum class PointKind(val raw: String) {
    VERTEX("vertex"),
    INTERSECTION("intersection"),
    X_INTERCEPT("x-intercept"),
    Y_INTERCEPT("y-intercept"),
    OTHER("other");

    companion object {
        fun fromRaw(value: String?): PointKind =
            entries.firstOrNull { it.raw.equals(value, ignoreCase = true) } ?: OTHER
    }
}

data class GraphPoint(
    val x: Double,
    val y: Double,
    val label: String,
    val kind: PointKind = PointKind.OTHER
)

data class GraphSpec(
    val xRange: Pair<Double, Double>,
    val yRange: Pair<Double, Double>,
    val functions: List<GraphFunction>,
    val points: List<GraphPoint>
)

data class MathSolution(
    val id: String,
    val title: String,
    val topic: String,
    val problemLatex: String,
    val steps: List<MathStep>,
    val exactResultLatex: String,
    val decimalApproximation: String? = null,
    val representedValue: String? = null,
    val fullNumberLatex: String? = null,
    val powerFormLatex: String? = null,
    val isOnlyPowersResult: Boolean = false,
    val graphSpec: GraphSpec? = null,
    val solveDurationMs: Double? = null,
    val solveSource: String? = null
)

data class QuickExample(
    val id: String,
    val label: String,
    val expression: String
)

data class MathOperatorDef(
    val id: String,
    val symbol: String,
    val name: String,
    val definition: String
)

object MathOperatorCatalog {
    val definitions: Map<String, MathOperatorDef> = listOf(
        MathOperatorDef(
            id = "add",
            symbol = "+",
            name = "Suma o adición",
            definition = "Combina dos cantidades en un total. En fracciones, solo se suman los numeradores cuando comparten el mismo denominador."
        ),
        MathOperatorDef(
            id = "sub",
            symbol = "−",
            name = "Resta o sustracción",
            definition = "Calcula la diferencia entre dos valores o indica un signo negativo opuesto respecto al cero."
        ),
        MathOperatorDef(
            id = "mul",
            symbol = "×",
            name = "Multiplicación",
            definition = "Producto entre dos expresiones. En fracciones se multiplica numerador por numerador y denominador por denominador."
        ),
        MathOperatorDef(
            id = "div",
            symbol = "÷",
            name = "División",
            definition = "Reparte o compara una cantidad entre otra. Al simplificar fracciones, dividir numerador y denominador por su MCD produce la forma irreducible."
        ),
        MathOperatorDef(
            id = "frac-line",
            symbol = "a/b",
            name = "Barra fraccionaria",
            definition = "Representa la razón exacta entre numerador (arriba) y denominador (abajo), equivalente a dividir ambos valores."
        ),
        MathOperatorDef(
            id = "eq",
            symbol = "=",
            name = "Igualdad",
            definition = "Establece que la expresión del lado izquierdo tiene exactamente el mismo valor que la del lado derecho."
        ),
        MathOperatorDef(
            id = "pm",
            symbol = "±",
            name = "Más o menos",
            definition = "Indica dos resultados posibles: uno sumando el término siguiente y otro restándolo (clave en la fórmula cuadrática)."
        ),
        MathOperatorDef(
            id = "sqrt",
            symbol = "√",
            name = "Raíz cuadrada",
            definition = "Calcula el número no negativo que al elevarse al cuadrado reproduce el valor bajo el radical."
        ),
        MathOperatorDef(
            id = "delta",
            symbol = "Δ",
            name = "Discriminante",
            definition = "En ax² + bx + c = 0, Δ = b² − 4ac determina cuántas soluciones reales existen: dos si Δ > 0, una si Δ = 0, ninguna real si Δ < 0."
        ),
        MathOperatorDef(
            id = "implies",
            symbol = "⇒",
            name = "Implicación lógica",
            definition = "Significa 'por lo tanto' o 'implica que': el paso siguiente se deduce directamente de la igualdad anterior."
        ),
        MathOperatorDef(
            id = "le",
            symbol = "≤",
            name = "Menor o igual que",
            definition = "Desigualdad no estricta: el valor izquierdo es más pequeño o exactamente igual al valor derecho."
        ),
        MathOperatorDef(
            id = "ge",
            symbol = "≥",
            name = "Mayor o igual que",
            definition = "Desigualdad no estricta: el valor izquierdo es mayor o exactamente igual al valor derecho."
        ),
        MathOperatorDef(
            id = "neq",
            symbol = "≠",
            name = "Distinto de",
            definition = "Indica que dos expresiones matemáticas no tienen el mismo valor."
        ),
        MathOperatorDef(
            id = "mcd",
            symbol = "MCD",
            name = "Máximo Común Divisor",
            definition = "Es el mayor número entero que divide exactamente al numerador y al denominador sin dejar residuo; permite reducir una fracción a su forma irreducible."
        ),
        MathOperatorDef(
            id = "pow",
            symbol = "aⁿ",
            name = "Potenciación",
            definition = "Indica cuántas veces se multiplica la base por sí misma. Por ejemplo, 7² significa 7 × 7 = 49."
        )
    ).associateBy { it.id }

    fun lookup(token: String): MathOperatorDef? {
        return when (token.trim()) {
            "+" -> definitions["add"]
            "-", "−" -> definitions["sub"]
            "*", "×", "·", "\\cdot", "\\times" -> definitions["mul"]
            "/", "÷", "\\div" -> definitions["div"]
            "frac-line" -> definitions["frac-line"]
            "=" -> definitions["eq"]
            "±", "\\pm" -> definitions["pm"]
            "√", "\\sqrt" -> definitions["sqrt"]
            "Δ", "\\Delta" -> definitions["delta"]
            "⇒", "\\implies" -> definitions["implies"]
            "≤", "<=", "\\le", "\\leq" -> definitions["le"]
            "≥", ">=", "\\ge", "\\geq" -> definitions["ge"]
            "≠", "!=", "\\neq" -> definitions["neq"]
            "MCD", "\\text{MCD}" -> definitions["mcd"]
            "^", "pow" -> definitions["pow"]
            else -> null
        }
    }
}

object MathSolutionJson {
    fun toJson(solution: MathSolution): JSONObject {
        val obj = JSONObject()
        obj.put("id", solution.id)
        obj.put("title", solution.title)
        obj.put("topic", solution.topic)
        obj.put("problemLatex", solution.problemLatex)
        obj.put("exactResultLatex", solution.exactResultLatex)
        if (!solution.decimalApproximation.isNullOrBlank()) {
            obj.put("decimalApproximation", solution.decimalApproximation)
        }
        if (!solution.representedValue.isNullOrBlank()) {
            obj.put("representedValue", solution.representedValue)
        }
        if (!solution.fullNumberLatex.isNullOrBlank()) {
            obj.put("fullNumberLatex", solution.fullNumberLatex)
        }
        if (!solution.powerFormLatex.isNullOrBlank()) {
            obj.put("powerFormLatex", solution.powerFormLatex)
        }
        if (solution.isOnlyPowersResult) {
            obj.put("isOnlyPowersResult", true)
        }

        val stepsArray = JSONArray()
        for (step in solution.steps) {
            val sObj = JSONObject()
            sObj.put("stepNumber", step.stepNumber)
            sObj.put("title", step.title)
            sObj.put("ruleApplied", step.ruleApplied)
            sObj.put("explanation", step.explanation)
            sObj.put("mathLatex", step.mathLatex)
            if (!step.simplificationNote.isNullOrBlank()) {
                sObj.put("simplificationNote", step.simplificationNote)
            }
            stepsArray.put(sObj)
        }
        obj.put("steps", stepsArray)

        solution.graphSpec?.let { g ->
            val gObj = JSONObject()
            gObj.put("xRange", JSONArray().apply {
                put(g.xRange.first)
                put(g.xRange.second)
            })
            gObj.put("yRange", JSONArray().apply {
                put(g.yRange.first)
                put(g.yRange.second)
            })

            val fnsArray = JSONArray()
            for (fn in g.functions) {
                fnsArray.put(JSONObject().apply {
                    put("expr", fn.expr)
                    put("latex", fn.latex)
                    put("label", fn.label)
                    put("color", fn.colorHex)
                })
            }
            gObj.put("functions", fnsArray)

            val ptsArray = JSONArray()
            for (pt in g.points) {
                ptsArray.put(JSONObject().apply {
                    put("x", pt.x)
                    put("y", pt.y)
                    put("label", pt.label)
                    put("kind", pt.kind.raw)
                })
            }
            gObj.put("points", ptsArray)
            obj.put("graphSpec", gObj)
        }
        return obj
    }

    fun fromJson(obj: JSONObject, fallbackId: String = "sol-${System.currentTimeMillis()}"): MathSolution {
        val id = obj.optString("id").ifBlank { fallbackId }
        val title = obj.optString("title").ifBlank { "Resolución paso a paso" }
        val topic = obj.optString("topic").ifBlank { "Matemáticas" }
        val problemLatex = obj.optString("problemLatex").ifBlank { "" }
        val exactResultLatex = obj.optString("exactResultLatex").ifBlank { "" }
        val decimalApprox = obj.optString("decimalApproximation").takeIf { it.isNotBlank() && it != "null" }
        val representedVal = obj.optString("representedValue").takeIf { it.isNotBlank() && it != "null" }
        val fullNumberLatex = obj.optString("fullNumberLatex").takeIf { it.isNotBlank() && it != "null" }
        val powerFormLatex = obj.optString("powerFormLatex").takeIf { it.isNotBlank() && it != "null" }
        val isOnlyPowersResult = obj.optBoolean("isOnlyPowersResult", false)

        val stepsList = mutableListOf<MathStep>()
        val stepsArr = obj.optJSONArray("steps")
        if (stepsArr != null) {
            val maxSteps = stepsArr.length().coerceAtMost(25)
            for (i in 0 until maxSteps) {
                val s = stepsArr.optJSONObject(i) ?: continue
                stepsList.add(
                    MathStep(
                        stepNumber = s.optInt("stepNumber", i + 1),
                        title = s.optString("title", "Paso ${i + 1}").take(250),
                        ruleApplied = s.optString("ruleApplied", "Procedimiento").take(250),
                        explanation = s.optString("explanation", "").take(1000),
                        mathLatex = s.optString("mathLatex", "").take(2000),
                        simplificationNote = s.optString("simplificationNote")
                            .takeIf { it.isNotBlank() && it != "null" }
                            ?.take(400)
                    )
                )
            }
        }

        val gObj = obj.optJSONObject("graphSpec")
        val graphSpec = if (gObj != null) parseGraphSpec(gObj) else null

        return MathSolution(
            id = id,
            title = title,
            topic = topic,
            problemLatex = problemLatex,
            steps = stepsList,
            exactResultLatex = exactResultLatex,
            decimalApproximation = decimalApprox,
            representedValue = representedVal,
            fullNumberLatex = fullNumberLatex,
            powerFormLatex = powerFormLatex,
            isOnlyPowersResult = isOnlyPowersResult,
            graphSpec = graphSpec
        )
    }

    private fun parseGraphSpec(gObj: JSONObject): GraphSpec? {
        val xArr = gObj.optJSONArray("xRange")
        val yArr = gObj.optJSONArray("yRange")
        val xRange = if (xArr != null && xArr.length() >= 2) {
            val a = xArr.optDouble(0, -6.0)
            val b = xArr.optDouble(1, 6.0)
            if (a < b && a.isFinite() && b.isFinite()) a to b else -6.0 to 6.0
        } else {
            -6.0 to 6.0
        }
        val yRange = if (yArr != null && yArr.length() >= 2) {
            val a = yArr.optDouble(0, -5.0)
            val b = yArr.optDouble(1, 5.0)
            if (a < b && a.isFinite() && b.isFinite()) a to b else -5.0 to 5.0
        } else {
            -5.0 to 5.0
        }

        val functions = mutableListOf<GraphFunction>()
        val fnsArr = gObj.optJSONArray("functions")
        if (fnsArr != null) {
            for (i in 0 until fnsArr.length()) {
                val f = fnsArr.optJSONObject(i) ?: continue
                val expr = f.optString("expr").trim()
                if (expr.isBlank()) continue
                functions.add(
                    GraphFunction(
                        expr = expr,
                        latex = f.optString("latex", "y = $expr"),
                        label = f.optString("label", "y = $expr"),
                        colorHex = f.optString("color").ifBlank { if (i == 0) "#0284C7" else "#059669" }
                    )
                )
            }
        }

        val points = mutableListOf<GraphPoint>()
        val ptsArr = gObj.optJSONArray("points")
        if (ptsArr != null) {
            for (i in 0 until ptsArr.length()) {
                val p = ptsArr.optJSONObject(i) ?: continue
                val x = p.optDouble("x", Double.NaN)
                val y = p.optDouble("y", Double.NaN)
                if (!x.isFinite() || !y.isFinite()) continue
                points.add(
                    GraphPoint(
                        x = x,
                        y = y,
                        label = p.optString("label", "(${x}, ${y})"),
                        kind = PointKind.fromRaw(p.optString("kind"))
                    )
                )
            }
        }

        if (functions.isEmpty() && points.isEmpty()) return null
        return GraphSpec(xRange = xRange, yRange = yRange, functions = functions, points = points)
    }

    fun listToJsonString(list: List<MathSolution>): String {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        return arr.toString()
    }

    fun listFromJsonString(json: String): List<MathSolution> {
        if (json.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { idx ->
                arr.optJSONObject(idx)?.let { fromJson(it) }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
