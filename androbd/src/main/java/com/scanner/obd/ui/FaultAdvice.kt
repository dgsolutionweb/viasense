package com.scanner.obd.ui

private class Family(val codes: IntRange, val explanation: String)

/** Usual causes by family of standard codes (SAE J2012), the same for every maker. First match wins. */
private val families = listOf(
    Family(100..104, "Leitura estranha do sensor de fluxo de ar. Costuma ser sensor sujo, conector ou entrada de ar falsa."),
    Family(105..109, "Leitura estranha do sensor de pressão do coletor (MAP). Costuma ser sensor, conector ou mangueira solta."),
    Family(110..114, "Leitura estranha da temperatura do ar de admissão. Costuma ser sensor ou conector."),
    Family(115..119, "Leitura estranha da temperatura do motor. Costuma ser sensor, conector ou nível do líquido de arrefecimento."),
    Family(120..124, "Leitura estranha da posição do acelerador ou da borboleta. Costuma ser sensor, conector ou borboleta suja."),
    Family(128..128, "O motor demora a esquentar. Costuma ser válvula termostática presa aberta."),
    Family(130..167, "Problema em um sensor de oxigênio ou no fio dele. Um vazamento no escapamento também pode causar isso."),
    Family(171..171, "Excesso de ar ou pouco combustível. Verifique entrada de ar falsa, filtro, sensor de ar e pressão do combustível."),
    Family(174..174, "Excesso de ar ou pouco combustível. Verifique entrada de ar falsa, filtro, sensor de ar e pressão do combustível."),
    Family(172..172, "Combustível demais ou pouco ar. Verifique filtro de ar, bicos e pressão do combustível."),
    Family(175..175, "Combustível demais ou pouco ar. Verifique filtro de ar, bicos e pressão do combustível."),
    Family(200..212, "Problema elétrico em um bico injetor. Verifique conector, fiação e o próprio bico."),
    Family(217..217, "O motor superaqueceu. Pare em local seguro, desligue e não abra o reservatório quente."),
    Family(234..234, "Pressão do turbo acima do esperado. Costuma ser a válvula que controla a pressão ou uma mangueira."),
    Family(299..299, "Pressão do turbo abaixo do esperado. Costuma ser mangueira solta, vazamento ou a válvula de controle."),
    Family(300..300, "Mais de um cilindro falha na queima. Verifique velas, bobinas, combustível e entrada de ar falsa."),
    Family(301..312, "Um cilindro falha na queima. Costuma ser vela, bobina ou bico. Trocar a bobina com a de outro cilindro ajuda a descobrir: se o código mudar junto, é ela."),
    Family(325..334, "Leitura estranha do sensor de detonação. Costuma ser sensor, conector ou fixação."),
    Family(335..349, "Leitura estranha do sensor de rotação ou de fase do motor. Costuma ser sensor, conector ou sincronismo."),
    Family(350..362, "Problema elétrico em uma bobina de ignição. Verifique conector, fiação e a própria bobina."),
    Family(420..439, "O catalisador limpa menos do que deveria. Antes de trocar a peça, verifique sensores de oxigênio, vazamentos e falhas de ignição."),
    Family(440..457, "Vazamento ou defeito no sistema de vapores do tanque. Comece conferindo a tampa do combustível."),
    Family(500..503, "Leitura estranha da velocidade do carro. Costuma ser sensor ou conector."),
    Family(560..563, "Tensão elétrica fora do normal. Verifique bateria, alternador e cabos."),
)

private fun powertrain(code: String): Int? =
    code.trim().uppercase().takeIf { it.matches(Regex("P0\\d{3}")) }?.drop(1)?.toInt()

/** What the code usually means for who owns the car; says so when it is not a known one. */
fun faultExplanation(code: String): String {
    val number = powertrain(code)
    return families.firstOrNull { number != null && number in it.codes }?.explanation
        ?: "Ainda não temos uma explicação para este código. Procure por ele junto com o modelo do carro ou mostre ao mecânico."
}

/** A short word of care. Nobody can say from a code alone that a car is fine to drive. */
fun drivingAdvice(codes: List<String>): String {
    val numbers = codes.mapNotNull(::powertrain)
    return when {
        217 in numbers -> "Pare e deixe o motor esfriar"
        numbers.any { it in 300..312 } -> "Evite acelerar forte"
        else -> "Verifique a causa"
    }
}

/** "AUTO, ISO 15765-4" and the like: how the adapter found the protocol says nothing to the user. */
fun protocolText(raw: String): String =
    raw.trim().replace(Regex("^AUTO\\b\\s*,?\\s*", RegexOption.IGNORE_CASE), "").trim(' ', ',').ifBlank { if (raw.isBlank()) "" else "Automático" }
