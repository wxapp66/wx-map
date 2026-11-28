// Port of metar-taf-parser src/commons/errors.ts (MIT, Alexander Harding).
package io.github.wxapp66.wxmap.metartaf

/** Base class of every error thrown by the parser. */
abstract class ParseError(message: String? = null, cause: Throwable? = null) : Exception(message, cause)

/** The input could not be parsed (any unexpected failure while parsing is wrapped in this). */
open class InvalidWeatherStatementError(message: String? = null, cause: Throwable? = null) :
    ParseError(message ?: "Invalid weather string", cause) {
    constructor(cause: Throwable) : this("Invalid weather string", cause)
}

/** Input is a partial TAF (`PART x OF y`), which is intentionally not supported. */
class PartialWeatherStatementError(partialMessage: String, val part: Int, val total: Int) :
    InvalidWeatherStatementError(
        "Invalid weather string: Input is partial TAF ($partialMessage), " +
            "see: https://github.com/aeharding/metar-taf-parser/issues/68",
    )

/** A command matched a token but could not parse it (e.g. an invalid CloudQuantity). */
class CommandExecutionError(message: String) : ParseError(message)

/** Should never occur. */
class UnexpectedParseError(message: String? = null) : ParseError(message)

/** Timestamp passed to [getCompositeForecastForDate] is outside the TAF validity. */
class TimestampOutOfBoundsError(message: String? = null) : ParseError(message)
