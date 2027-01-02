package com.scanner.obd.ui

/** [codes] are ranges of the four digits after the letter, as in "0100-010F 0110-0114". */
private class Family(codes: String, val explanation: String) {
    private val ranges = codes.split(' ').map { it.substringBefore('-') to it.substringAfter('-') }

    operator fun contains(digits: String) = ranges.any { (first, last) -> digits >= first && digits <= last }
}

/** Usual causes by family of standard codes (SAE J2012), the same for every maker. First match wins. */
private val engineFamilies = listOf(
    Family("0016-0019 0008-0009", "O virabrequim e o comando de válvulas estão fora de sincronismo. Pode ser corrente ou correia dentada, ou um dos sensores. Evite rodar até verificar: se a correia ou a corrente pular, o motor pode quebrar."),
    Family("000A-000D 0010-0015 0020-0025 2088-2095", "O comando de válvulas variável não obedece como deveria. Comece pelo nível e estado do óleo; depois, a válvula solenoide e o conector dela."),
    Family("0030-0032 0036-0038 0042-0044 0050-0052 0053-0064 0135-0135 0141-0141 0147-0147 0155-0155 0161-0161 0167-0167 2231-2236", "O aquecimento de um sensor de oxigênio (sonda lambda) não funciona. Comece pelo fusível e pelo conector; depois, o próprio sensor."),
    Family("0033-0035 0039-0039 0045-004F 0234-0234 2261-2261", "O turbo trabalha com pressão errada ou não obedece. Comece pelas mangueiras e pela válvula que controla a pressão. Evite acelerar forte até resolver."),
    Family("0299-0299 2263-2263 2262-2262", "Pressão do turbo abaixo do esperado. Costuma ser mangueira solta, vazamento ou a válvula de controle."),
    Family("0235-0242 2562-2566 2586-2590", "Leitura estranha da pressão ou da posição do controle do turbo. Costuma ser sensor, conector ou mangueira."),
    Family("0243-0250", "Problema na válvula de alívio do turbo. Verifique mangueira de vácuo, conector e a própria válvula."),
    Family("0068-006D", "Dois sensores de ar contam histórias diferentes. Costuma ser entrada de ar falsa, sensor sujo ou borboleta suja."),
    Family("0070-0074", "Leitura estranha do sensor de temperatura externa. Costuma ser sensor ou conector."),
    Family("0087-0088 0089-0092 0190-0194 2293-2296 018A-018E", "A pressão do combustível está fora do esperado ou não é lida direito. Comece pelo filtro e pela bomba; depois, o sensor e o regulador de pressão."),
    Family("0093-0094", "O carro detectou vazamento no sistema de combustível. Pare, não fume por perto e procure cheiro ou marca de combustível antes de ligar de novo."),
    Family("0100-0104 010A-010F", "Leitura estranha do sensor de fluxo de ar. Costuma ser sensor sujo, conector ou entrada de ar falsa."),
    Family("0105-0109", "Leitura estranha do sensor de pressão do coletor (MAP). Costuma ser sensor, conector ou mangueira solta."),
    Family("0095-009A 0110-0114 0127-0127 2199-2199", "Leitura estranha da temperatura do ar de admissão. Costuma ser sensor ou conector."),
    Family("0115-011F 2182-2186", "Leitura estranha da temperatura do motor. Costuma ser sensor, conector ou nível do líquido de arrefecimento."),
    Family("0120-0124 0220-0229 2120-2140 2109-2109 2113-2117 2163-2168", "Leitura estranha da posição do acelerador ou da borboleta. Costuma ser sensor, conector ou borboleta suja. O carro pode perder força para se proteger."),
    Family("0125-0126 0128-0128 0597-0599 2181-2181", "O motor demora a esquentar ou não mantém a temperatura. Costuma ser válvula termostática presa aberta. Confira também o nível do líquido de arrefecimento, com o motor frio."),
    Family("0130-0134 0136-0140 0142-0146 0150-0154 0156-0160 0162-0166 0040-0041 2195-2198 2237-2256 2270-2278 2297-2298 2414-2417 2626-2631 2A00-2A09", "Problema em um sensor de oxigênio ou no fio dele. Um vazamento no escapamento também pode causar isso."),
    Family("0148-0149 0251-025F 0260-0260 0216-0216 020A-020F 021A-021F 2672-2674", "O ponto ou a quantidade de injeção está fora do esperado, comum em motor a diesel. Verifique filtro, ar na linha e a bomba injetora."),
    Family("0169-0169 0176-0179", "O carro não reconhece bem a mistura de etanol e gasolina. Pode ser combustível ruim ou adulterado. Se começou após abastecer, rode até trocar o tanque e veja se o código volta."),
    Family("0168-0168 0180-0189", "Leitura estranha da temperatura do combustível. Costuma ser sensor ou conector."),
    Family("0170-0170 0173-0173", "A correção de combustível passou do normal. Verifique entrada de ar falsa, pressão do combustível e sensor de oxigênio."),
    Family("0171-0171 0174-0174 2177-2177 2179-2179 2187-2187 2189-2189 2191-2191 2193-2193 2096-2096 2098-2098", "Excesso de ar ou pouco combustível. Verifique entrada de ar falsa, filtro, sensor de ar e pressão do combustível."),
    Family("0172-0172 0175-0175 2178-2178 2180-2180 2188-2188 2190-2190 2192-2192 2194-2194 2097-2097 2099-2099", "Combustível demais ou pouco ar. Verifique filtro de ar, bicos e pressão do combustível."),
    Family("0195-0199", "Leitura estranha da temperatura do óleo do motor. Costuma ser sensor ou conector."),
    Family("0200-0209 0210-0212 0261-0262 0264-0265 0267-0268 0270-0271 0273-0274 0276-0277 0279-0280 0282-0283 0285-0286 0288-0289 0291-0292 0294-0295 2146-2157 062D-062E", "Problema elétrico em um bico injetor. Verifique conector, fiação e o próprio bico."),
    Family("0213-0214", "Problema na injeção de partida a frio. Em carro flex, veja o reservatório de gasolina, o relé e o bico de partida, se houver."),
    Family("0217-0217", "O motor superaqueceu. Pare em local seguro, desligue e não abra o reservatório quente."),
    Family("0218-0218", "O câmbio superaqueceu. Pare em local seguro e deixe esfriar. Depois, verifique nível e estado do óleo do câmbio."),
    Family("0219-0219", "A rotação passou do limite. Pode ter sido uma redução de marcha forte. Se voltar, mostre ao mecânico."),
    Family("0230-0233 0627-0629 025A-025D 2632-2636", "Problema elétrico na bomba de combustível. Comece pelo fusível e pelo relé. O carro pode morrer ou não pegar."),
    Family("0263-0263 0266-0266 0269-0269 0272-0272 0275-0275 0278-0278 0281-0281 0284-0284", "Um cilindro trabalha menos que os outros. Verifique bico, vela, bobina e compressão."),
    Family("0298-0298", "O óleo do motor esquentou demais. Pare em local seguro, desligue e confira o nível depois que esfriar."),
    Family("0300-0300 0314-0314 0316-0316 0363-0363", "O motor falha na queima. Verifique velas, bobinas, combustível e entrada de ar falsa. Com a luz piscando, não force o motor: isso pode estragar o catalisador."),
    Family("0301-0312", "Um cilindro falha na queima. Costuma ser vela, bobina ou bico. Trocar a bobina com a de outro cilindro ajuda a descobrir: se o código mudar junto, é ela."),
    Family("0313-0313", "O motor falhou com o tanque quase vazio. Abasteça, apague o código e veja se ele volta."),
    Family("0324-0334", "Leitura estranha do sensor de detonação. Costuma ser sensor, conector ou fixação."),
    Family("0315-0315 0320-0323 0335-0339 0385-0389 0370-0379", "Leitura estranha do sensor de rotação (virabrequim). Costuma ser sensor, conector ou roda dentada suja. O carro pode morrer ou não pegar."),
    Family("0340-0349 0365-0369 0390-0394", "Leitura estranha do sensor de fase (comando de válvulas). Costuma ser sensor ou conector; se não for, verifique o sincronismo da correia ou corrente."),
    Family("0350-0362 2300-2335", "Problema elétrico em uma bobina de ignição. Verifique conector, fiação e a própria bobina."),
    Family("0380-0384 066A-0683 068C-068F", "Problema nas velas aquecedoras do motor a diesel. Comece pelo fusível e pelo relé. O carro fica difícil de pegar no frio."),
    Family("0400-0409 040A-040F 041A-041F 0486-0490 2141-2145 2413-2413 2425-2427 2457-2457", "A recirculação de gases (EGR) não funciona como deveria. Costuma ser válvula suja de carvão, conector ou mangueira."),
    Family("0410-0419 0491-0492 2257-2260 2430-2449", "Problema no ar secundário, que ajuda a limpar os gases na partida fria. Verifique bomba, relé, válvula e mangueiras."),
    Family("0420-0424 0430-0434", "O catalisador limpa menos do que deveria. Antes de trocar a peça, verifique sensores de oxigênio, vazamentos e falhas de ignição."),
    Family("0425-0429 0435-0439 042A-042F 043A-043D 0544-054F 2031-2036 2080-2087 2428-242E", "Leitura estranha da temperatura do escapamento ou do catalisador. Costuma ser sensor ou conector."),
    Family("0440-0442 0446-0449 0450-0457 043E-043F 0498-0499 2400-2412 2418-2422 2450-2451", "Vazamento ou defeito no sistema de vapores do tanque. Comece conferindo a tampa do combustível."),
    Family("0443-0445 0458-0459 0465-0469 0496-0497 2024-2028", "Problema na válvula de purga, que leva os vapores do tanque para o motor. Costuma ser a válvula, o conector ou uma mangueira."),
    Family("0460-0464 2065-2069", "Leitura estranha do nível de combustível. Costuma ser a boia do tanque ou o conector. Não confie no marcador até resolver."),
    Family("0470-0479 047A-047F", "Leitura estranha da pressão do escapamento. Costuma ser sensor, mangueira ou escapamento entupido."),
    Family("0480-0485 0493-0495 0526-0529 0691-0696", "A ventoinha do radiador não responde. Comece pelo fusível e pelo relé. Fique de olho na temperatura, principalmente no trânsito."),
    Family("0500-0503 2158-2162 0608-0609", "Leitura estranha da velocidade do carro. Costuma ser sensor ou conector."),
    Family("0504-0504 0571-0573 0703-0703 0719-0719 0724-0724 2299-2299", "O sinal do pedal de freio não bate. Costuma ser o interruptor do pedal. Confira se as luzes de freio acendem."),
    Family("0505-050F 0510-0511 0518-0519", "Marcha lenta fora do normal. Costuma ser borboleta suja, entrada de ar falsa ou o atuador de marcha lenta."),
    Family("0512-0512 0615-0617", "Problema elétrico no comando da partida. Verifique bateria, relé e chave de ignição."),
    Family("0513-0513 0633-0633 0648-0648", "O imobilizador não reconheceu a chave. Tente a chave reserva. Se resolver, a primeira precisa ser programada de novo."),
    Family("0524-0524", "Pressão do óleo baixa demais. Pare e desligue o motor agora. Confira o nível e não rode até descobrir a causa."),
    Family("0520-0523", "Leitura estranha da pressão do óleo. Confira o nível antes de tudo. Se estiver certo, costuma ser o sensor."),
    Family("0530-0539 2515-2518", "Problema no ar-condicionado, no sensor ou na carga de gás. Não impede o carro de rodar."),
    Family("0540-0543 0640-0640 2604-2609", "Problema no aquecedor do ar de admissão. Verifique fusível, relé e conector."),
    Family("0550-0554 0635-0637", "Problema na direção assistida ou no sensor dela. Confira o fluido, se houver. O volante pode ficar pesado."),
    Family("0555-0559", "Leitura estranha do vácuo do servofreio. Se o pedal ficar duro, não rode com o carro."),
    Family("0560-0563", "Tensão elétrica fora do normal. Verifique bateria, alternador e cabos."),
    Family("0620-0626 063A-063D 065A-065C 2500-2504", "Problema no alternador ou no fio dele. Verifique correia, conector e carga da bateria. Sem carga, o carro para quando a bateria acabar."),
    Family("0525-0525 0564-0570 056A-056F 0574-0596 2583-2583", "Problema no piloto automático ou nos botões dele. Não impede o carro de rodar."),
    Family("0600-0600 0601-0607 060A-060F 0610-0614 061A-061F 062B-062C 062F-062F 0630-0632 0634-0634 0666-0668 2107-2108 2610-2610", "A central do motor achou um erro nela mesma ou na programação. Antes de pensar em trocar, verifique bateria fraca, aterramento e conectores."),
    Family("0638-0639 2100-2106 2110-2112 2118-2119 2072-2072 2172-2176 063E-063E", "A borboleta eletrônica não obedece como deveria. Costuma ser borboleta suja, conector ou o motor dela. O carro pode perder força para se proteger."),
    Family("0641-0643 0651-0653 0697-0699 0657-0659 2669-2671 2684-2686", "A alimentação elétrica de vários sensores está errada. Um sensor ou fio em curto derruba os outros: o mecânico costuma desligar um por um até achar."),
    Family("0645-0647", "Problema elétrico na embreagem do compressor do ar-condicionado. Não impede o carro de rodar."),
    Family("0649-0650 0654-0656 0621-0624", "Problema em uma luz ou em um marcador do painel. Verifique o fio e o painel."),
    Family("0685-0690 068A-068B 2505-2511", "Problema na alimentação da central do motor. Verifique bateria, fusíveis, relé principal e chave de ignição."),
    Family("0704-0704 0805-080A 0830-0835 083F-083F", "Leitura estranha do pedal da embreagem. Costuma ser o interruptor do pedal."),
    Family("0705-0709 0820-0829 0850-0855 0814-0816 081C-081D 2800-2806", "O câmbio não sabe ao certo a posição da alavanca. Costuma ser o sensor de posição ou o ajuste do cabo."),
    Family("0710-0714 2740-2744 070A-070F 0897-0897 0867-0869", "Problema na temperatura, no nível ou no estado do óleo do câmbio. Comece conferindo o óleo."),
    Family("0715-0718 0720-0723 0725-0729 0791-0794 2745-2752 2765-2768 2784-2784", "Leitura estranha de uma rotação dentro do câmbio. Costuma ser sensor ou conector."),
    Family("0730-0736 076F-076F 0780-0784 0893-0896 0811-0811 081E-081E", "O câmbio patina ou troca de marcha errado. Comece pelo nível e estado do óleo do câmbio. Evite forçar o carro."),
    Family("0740-0744 2756-2764 2769-2770 2783-2783", "A embreagem do conversor de torque não trava como deveria. Comece pelo óleo do câmbio. O consumo pode subir."),
    Family("0745-0779 0785-0789 0795-0799 0960-0999 2700-2739 2807-2829 282A-282F 075A-075F 076A-076E 281A-281F", "Problema em uma válvula que comanda o câmbio. Comece pelo óleo e pelo conector do câmbio."),
    Family("0900-0959 2785-2789", "Problema no câmbio automatizado, no atuador da embreagem ou das marchas. Comece pelo fluido e pela bomba do atuador; depois, pode ser preciso refazer o aprendizado."),
    Family("0700-0702 0800-0802 0613-0613 0863-0865 0880-0892 0898-0899", "O módulo do câmbio pediu para acender a luz. O motivo está gravado nele: um scanner que leia o câmbio mostra o código certo."),
    Family("0836-0839 2771-2774", "Problema no interruptor da tração 4x4. Verifique conector e fiação."),
    Family("0A00-0AFF 0B00-0BFF", "Código do sistema híbrido ou elétrico. Há alta tensão envolvida: não mexa nos cabos laranja e leve a uma oficina preparada."),
    Family("2000-2003 242F-242F 244A-244F 2452-2456 2458-2459 2463-2463", "Problema no filtro de partículas do motor a diesel. Uma viagem mais longa em rodovia pode ajudar a limpar. Se a luz ficar, procure a oficina."),
    Family("2037-2064 203A-203F 204A-204F 205A-205F 2200-2225", "Problema no sistema de Arla 32 ou no sensor de NOx, em motor a diesel. Confira o nível e a qualidade do Arla."),
    Family("2004-2023 2070-2071 2073-2079 0660-0665", "As borboletas do coletor de admissão não se movem como deveriam. Costuma ser sujeira, mangueira de vácuo ou o atuador."),
    Family("2226-2230 0129-0129", "Leitura estranha da pressão atmosférica. Costuma ser sensor ou conector."),
    Family("2264-2269", "Água no combustível. Drene o filtro separador e desconfie do último abastecimento."),
    Family("2279-2282", "O motor puxa ar por um lugar errado. Procure mangueira solta ou rachada entre o filtro e o motor."),
    Family("2336-2339", "O motor bate pino acima do normal. Pode ser combustível ruim. Evite acelerar forte e troque de posto no próximo tanque."),
    Family("250A-250F 252A-252F 253F-253F", "Nível ou estado do óleo do motor fora do normal. Confira a vareta com o carro no plano."),
    Family("2556-2560", "Nível do líquido de arrefecimento baixo ou sensor com defeito. Confira o reservatório com o motor frio."),
    Family("2600-2603 2681-2683", "Problema na bomba ou na válvula do líquido de arrefecimento. Fique de olho na temperatura do motor."),
    Family("2610-2625", "A central do motor achou um sinal elétrico fora do esperado. Verifique conectores e fiação do item no título."),
    Family("2645-2668 264A-264F 265A-265F 266A-266F 267A-267F 3400-3497", "Problema no sistema que muda a abertura das válvulas. Comece pelo nível e estado do óleo do motor."),
    Family("0026-0029 0075-0086", "Problema na válvula solenoide que comanda as válvulas do motor. Comece pelo óleo e pelo conector."),
)

private val networkFamilies = listOf(
    Family("0001-0099", "Falha na rede de comunicação entre os módulos do carro. Comece por bateria fraca, aterramento e conectores molhados ou oxidados."),
    Family("0100-0100", "Os outros módulos não conseguem falar com a central do motor. Verifique bateria, fusíveis e aterramento. O carro pode não pegar."),
    Family("0101-0103", "A central do motor não consegue falar com o câmbio. Verifique fusíveis, bateria e o conector do módulo do câmbio."),
    Family("0121-0122 0129-0129", "Sem comunicação com o módulo dos freios (ABS). O freio comum funciona, mas o ABS pode não atuar. Dirija com cuidado."),
    Family("0131-0131", "Sem comunicação com a direção elétrica. O volante pode ficar pesado de repente."),
    Family("0140-0149", "Sem comunicação com a central da carroceria, que cuida de luzes, travas e vidros. Verifique fusíveis e bateria."),
    Family("0151-0159", "Sem comunicação com o airbag ou com o painel. Verifique fusíveis e conectores. Se for o airbag, ele pode não abrir em uma batida."),
    Family("0167-0168", "Sem comunicação com o imobilizador. O carro pode não pegar."),
    Family("0100-02FF", "Um módulo do carro parou de responder. Comece por bateria, fusíveis e conectores. Se vários códigos U aparecerem juntos, a causa costuma ser uma só."),
    Family("0300-03FF", "As versões dos programas dos módulos não combinam. Costuma aparecer depois da troca ou da programação de um módulo."),
    Family("0400-05FF", "Um módulo recebeu dados errados de outro. Procure primeiro os códigos do módulo citado no título."),
)

private val CODE = Regex("[PCBU][0-3][0-9A-F]{3}")

private fun clean(code: String): String = code.trim().uppercase().takeIf { it.matches(CODE) }.orEmpty()

/** The usual causes of a standard code; null when it is not a known one. */
private fun standardExplanation(code: String): String? {
    val digits = clean(code).drop(1)
    val families = when (clean(code).firstOrNull()) {
        'P' -> engineFamilies
        'U' -> networkFamilies
        else -> return null
    }
    return families.firstOrNull { digits in it }?.explanation
}

/** Codes each maker defines for itself: the same one means another thing in another brand. */
fun isMakerCode(code: String): Boolean {
    val c = clean(code)
    return when {
        c.isEmpty() -> false
        c[0] == 'P' -> c[1] == '1' || (c[1] == '3' && c[2] < '4')
        else -> c[1] == '1' || c[1] == '2'
    }
}

/** What the code usually means for who owns the car; says so when it is not a known one. */
fun faultExplanation(code: String, make: CarMake? = null): String {
    if (!isMakerCode(code)) {
        return standardExplanation(code)
            ?: "Ainda não temos uma explicação para este código. Pesquise por ele ou mostre ao mecânico."
    }
    return when {
        make == null -> "Cada marca dá um significado a este código. Informe a marca do carro para ver o que ele quer dizer."
        makerTitle(code, make) != null -> "Significado usado pela ${make.label}, que pode mudar conforme o modelo e o ano. Confirme com o mecânico antes de trocar peças."
        make == CarMake.OTHER -> "Código próprio da marca do carro, sem significado na nossa lista. Pesquise por ele ou mostre ao mecânico."
        else -> "Código próprio da ${make.label}, sem significado na nossa lista. Pesquise por ele ou mostre ao mecânico."
    }
}

/** The title of a maker code, or null for the standard ones, which the library names. */
fun makerCodeTitle(code: String, make: CarMake?): String? =
    if (isMakerCode(code)) makerTitle(code, make) ?: "Código próprio da marca" else null

/** What to type in a web search to learn about the code. */
fun faultSearch(code: String, make: CarMake?): String =
    listOfNotNull("código de falha", code.trim().uppercase(), make?.takeIf { it != CarMake.OTHER }?.label).joinToString(" ")

/** A short word of care. Nobody can say from a code alone that a car is fine to drive. */
fun drivingAdvice(codes: List<String>): String {
    val known = codes.map(::clean)
    return when {
        "P0524" in known -> "Pare e desligue o motor: óleo sem pressão"
        "P0093" in known || "P0094" in known -> "Pare: pode haver vazamento de combustível"
        known.any { it == "P0217" || it == "P0298" } -> "Pare e deixe o motor esfriar"
        "P0218" in known -> "Pare e deixe o câmbio esfriar"
        known.any { it in "P0300".."P0312" || it == "P0234" } -> "Evite acelerar forte"
        else -> "Verifique a causa"
    }
}

/** "AUTO, ISO 15765-4" and the like: how the adapter found the protocol says nothing to the user. */
fun protocolText(raw: String): String =
    raw.trim().replace(Regex("^AUTO\\b\\s*,?\\s*", RegexOption.IGNORE_CASE), "").trim(' ', ',').ifBlank { if (raw.isBlank()) "" else "Automático" }
