package network.marsys.smarthome.hub.infrastructure.mqtt

class PublishException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
