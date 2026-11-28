// Port of metar-taf-parser src/command/{common,metar,taf}.ts and src/command/{metar,taf}/*.ts
// (MIT, Alexander Harding).
package io.github.wxapp66.wxmap.metartaf

// ---- common commands (METAR, TAF and trends) ---------------------------------------------------

internal interface CommonCommand {
    fun canParse(input: String): Boolean
    fun execute(container: AbstractWeatherContainer, input: String): Boolean
}

private fun makeWind(direction: String, speed: String, gust: String?, unit: SpeedUnit) = Wind(
    speed = jsInt(speed),
    direction = degreesToCardinal(direction),
    degrees = if (direction != "VRB") jsIntOrNull(direction) else null,
    gust = if (gust.truthy()) jsIntOrNull(gust!!) else null,
    unit = unit,
)

internal class CloudCommand : CommonCommand {
    private val regex =
        Regex("^([A-Z]{3})(?:/{3}|(\\d{3}))?(?:/{3}|(?:([A-Z]{2,3})(?:/([A-Z]{2,3}))?))?\\z")

    fun parse(cloudString: String): Cloud? {
        val m = regex.find(cloudString) ?: return null
        val quantity = enumOf<CloudQuantity>(m.g(1))
        val height = m.g(2)?.let { 100 * jsInt(it) }?.takeIf { it != 0 }
        val type = if (m.g(3).truthy()) enumOf<CloudType>(m.g(3)) else null
        val secondaryType = if (m.g(4).truthy()) enumOf<CloudType>(m.g(4)) else null
        return Cloud(height, quantity, type, secondaryType)
    }

    override fun execute(container: AbstractWeatherContainer, input: String): Boolean {
        val cloud = parse(input) ?: return false
        container.clouds.add(cloud)
        return true
    }

    override fun canParse(input: String): Boolean = input != "NSW" && regex.containsMatchIn(input)
}

internal class MainVisibilityCommand : CommonCommand {
    private val regex = Regex("^(\\d{4})(|NDV)\\z")
    override fun canParse(input: String) = regex.containsMatchIn(input)
    override fun execute(container: AbstractWeatherContainer, input: String): Boolean {
        val m = regex.find(input) ?: return false
        val distance = convertVisibility(m.g(1)!!)
        if (container.visibility == null) container.visibility = distance
        if (m.g(2) == "NDV") container.visibility!!.ndv = true
        return true
    }
}

internal class WindCommand : CommonCommand {
    private val regex = Regex("^(VRB|000|[0-3]\\d{2})(\\d{2})G?(\\d{2,3})?(KT|MPS|KM/H)?")
    override fun canParse(input: String) = regex.containsMatchIn(input)
    fun parseWind(input: String): Wind {
        val m = regex.find(input) ?: throw UnexpectedParseError("Wind should be defined")
        return makeWind(m.g(1)!!, m.g(2)!!, m.g(3), enumOf(m.g(4).takeIf { it.truthy() } ?: "KT"))
    }
    override fun execute(container: AbstractWeatherContainer, input: String): Boolean {
        container.wind = parseWind(input)
        return true
    }
}

internal class WindVariationCommand : CommonCommand {
    private val regex = Regex("^(\\d{3})V(\\d{3})")
    override fun canParse(input: String) = regex.containsMatchIn(input)
    override fun execute(container: AbstractWeatherContainer, input: String): Boolean {
        val wind = container.wind ?: throw UnexpectedParseError()
        val m = regex.find(input) ?: throw UnexpectedParseError("Wind should be defined")
        wind.minVariation = jsInt(m.g(1)!!)
        wind.maxVariation = jsInt(m.g(2)!!)
        return true
    }
}

internal class WindShearCommand : CommonCommand {
    private val regex = Regex("^WS(\\d{3})/(\\w{3})(\\d{2})G?(\\d{2,3})?(KT|MPS|KM/H)")
    override fun canParse(input: String) = regex.containsMatchIn(input)
    override fun execute(container: AbstractWeatherContainer, input: String): Boolean {
        val m = regex.find(input) ?: throw UnexpectedParseError("Wind shear should be defined")
        val w = makeWind(m.g(2)!!, m.g(3)!!, m.g(4), enumOf(m.g(5)))
        container.windShear = WindShear(w.speed, w.direction, w.degrees, w.gust, w.unit, 100 * jsInt(m.g(1)!!))
        return true
    }
}

internal class VerticalVisibilityCommand : CommonCommand {
    private val regex = Regex("^VV(\\d{3})\\z")
    override fun canParse(input: String) = regex.containsMatchIn(input)
    override fun execute(container: AbstractWeatherContainer, input: String): Boolean {
        val m = regex.find(input) ?: throw UnexpectedParseError("Vertical visibility should be defined")
        container.verticalVisibility = 100 * jsInt(m.g(1)!!)
        return true
    }
}

internal class MinimalVisibilityCommand : CommonCommand {
    private val regex = Regex("^(\\d{4}[NnEeSsWw]{1,2})\\z")
    override fun canParse(input: String) = regex.containsMatchIn(input)
    override fun execute(container: AbstractWeatherContainer, input: String): Boolean {
        val m = regex.find(input) ?: throw UnexpectedParseError("Vertical visibility should be defined")
        val visibility = container.visibility
            ?: throw UnexpectedParseError("container.visibility not instantiated")
        visibility.min = MinVisibility(jsInt(m.g(1)!!.jsSlice(0, 4)), m.g(1)!!.jsSlice(4))
        return true
    }
}

internal class MainVisibilityNauticalMilesCommand : CommonCommand {
    private val regex = Regex("^(P|M)?(\\d)*($JS_WS)?((\\d/\\d)?SM)\\z")
    override fun canParse(input: String) = regex.containsMatchIn(input)
    override fun execute(container: AbstractWeatherContainer, input: String): Boolean {
        container.visibility = convertNauticalMilesVisibility(input)
        return true
    }
}

internal class CommonCommandSupplier {
    private val commands = listOf(
        WindShearCommand(), WindCommand(), WindVariationCommand(), MainVisibilityCommand(),
        MainVisibilityNauticalMilesCommand(), MinimalVisibilityCommand(), VerticalVisibilityCommand(),
        CloudCommand(),
    )
    fun get(input: String): CommonCommand? = commands.firstOrNull { it.canParse(input) }
}

// ---- METAR-only commands -----------------------------------------------------------------------

internal interface MetarCommand {
    fun canParse(input: String): Boolean
    fun execute(metar: Metar, input: String)
}

internal class AltimeterCommand : MetarCommand {
    private val regex = Regex("^Q(\\d{4})\\z")
    override fun canParse(input: String) = regex.containsMatchIn(input)
    override fun execute(metar: Metar, input: String) {
        val m = regex.find(input) ?: throw UnexpectedParseError("Match not found")
        metar.altimeter = Altimeter(jsNumber(m.g(1)!!), AltimeterUnit.HPa)
    }
}

internal class AltimeterMercuryCommand : MetarCommand {
    private val regex = Regex("^A(\\d{4})\\z")
    override fun canParse(input: String) = regex.containsMatchIn(input)
    override fun execute(metar: Metar, input: String) {
        val m = regex.find(input) ?: throw UnexpectedParseError("Match not found")
        metar.altimeter = Altimeter(jsNumber(m.g(1)!!) / 100, AltimeterUnit.InHg)
    }
}

internal class TemperatureCommand : MetarCommand {
    private val regex = Regex("^(M?\\d{2})/(M?\\d{2})\\z")
    override fun canParse(input: String) = regex.containsMatchIn(input)
    override fun execute(metar: Metar, input: String) {
        val m = regex.find(input) ?: throw UnexpectedParseError("Match not found")
        metar.temperature = convertTemperature(m.g(1)!!).toInt()
        metar.dewPoint = convertTemperature(m.g(2)!!).toInt()
    }
}

internal class RunwayCommand : MetarCommand {
    private val genericRegex = Regex("^(R\\d{2}\\w?/)")
    private val runwayMaxRangeRegex =
        Regex("^R(\\d{2}\\w?)/(\\d{4})V([MP])?(\\d{3,4})(?:([UDN])|(FT)(?:/([UDN]))?)\\z")
    private val runwayRegex = Regex("^R(\\d{2}\\w?)/([MP])?(\\d{4})(?:([UDN])|(FT)(?:/([UDN]))?)\\z")
    private val runwayDepositRegex = Regex("^R(\\d{2}\\w?)/([/\\d])([/\\d])(//|\\d{2})(//|\\d{2})\\z")

    override fun canParse(input: String) = genericRegex.containsMatchIn(input)

    override fun execute(metar: Metar, input: String) {
        runwayDepositRegex.find(input)?.let { m ->
            val depositType = enumOf<DepositType>(m.g(2))
            val coverage = enumOf<DepositCoverage>(m.g(3))
            metar.runwaysInfo.add(RunwayInfoDeposit(m.g(1)!!, depositType, coverage, m.g(4), m.g(5)))
            return
        }
        runwayRegex.find(input)?.let { m ->
            val indicator = if (m.g(2).truthy()) enumOf<ValueIndicator>(m.g(2)) else null
            val trend = when {
                m.g(6).truthy() -> enumOf<RunwayInfoTrend>(m.g(6))
                m.g(4).truthy() -> enumOf<RunwayInfoTrend>(m.g(4))
                else -> null
            }
            val unit = if (m.g(5).truthy()) enumOf<RunwayInfoUnit>(m.g(5)) else RunwayInfoUnit.Meters
            metar.runwaysInfo.add(RunwayInfoRange(m.g(1)!!, jsInt(m.g(3)!!), null, indicator, trend, unit))
            return
        }
        runwayMaxRangeRegex.find(input)?.let { m ->
            val indicator = if (m.g(3).truthy()) enumOf<ValueIndicator>(m.g(3)) else null
            val trend = when {
                m.g(7).truthy() -> enumOf<RunwayInfoTrend>(m.g(7))
                m.g(5).truthy() -> enumOf<RunwayInfoTrend>(m.g(5))
                else -> null
            }
            val unit = if (m.g(6).truthy()) enumOf<RunwayInfoUnit>(m.g(6)) else RunwayInfoUnit.Meters
            metar.runwaysInfo.add(
                RunwayInfoRange(m.g(1)!!, jsInt(m.g(2)!!), jsInt(m.g(4)!!), indicator, trend, unit),
            )
        }
    }
}

internal class MetarCommandSupplier {
    private val commands = listOf(RunwayCommand(), TemperatureCommand(), AltimeterCommand(), AltimeterMercuryCommand())
    fun get(input: String): MetarCommand? = commands.firstOrNull { it.canParse(input) }
}

// ---- TAF-only commands -------------------------------------------------------------------------

internal interface TafCommand {
    fun canParse(input: String): Boolean
    fun execute(container: TafGroups, input: String)
}

internal class IcingCommand : TafCommand {
    private val regex = Regex("^6(\\d)(\\d{3})(\\d)\\z")
    override fun canParse(input: String) = regex.containsMatchIn(input)
    override fun execute(container: TafGroups, input: String) {
        val m = regex.find(input) ?: throw UnexpectedParseError("Match not found")
        val list = container.icing ?: mutableListOf<Icing>().also { container.icing = it }
        list.add(Icing(enumOf(m.g(1)), jsInt(m.g(2)!!) * 100, jsInt(m.g(3)!!) * 1000))
    }
}

internal class TurbulenceCommand : TafCommand {
    private val regex = Regex("^5(\\d|X)(\\d{3})(\\d)\\z")
    override fun canParse(input: String) = regex.containsMatchIn(input)
    override fun execute(container: TafGroups, input: String) {
        val m = regex.find(input) ?: throw UnexpectedParseError("Match not found")
        val list = container.turbulence ?: mutableListOf<Turbulence>().also { container.turbulence = it }
        list.add(Turbulence(enumOf(m.g(1)), jsInt(m.g(2)!!) * 100, jsInt(m.g(3)!!) * 1000))
    }
}

internal class TafCommandSupplier {
    private val commands = listOf(TurbulenceCommand(), IcingCommand())
    fun get(input: String): TafCommand? = commands.firstOrNull { it.canParse(input) }
}
