# Capítulo 16 - Audio

Hasta este momento hemos estado tratando con gráficos, pero otro aspecto clave de todo juego es el audio. En este capítulo añadiremos soporte para sonido.

Puedes encontrar el código fuente completo de este capítulo [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-16).

## OpenAL

La capacidad de audio se abordará en este capítulo con la ayuda de [OpenAL](https://www.openal.org) (Open Audio Library). OpenAL es la contraparte de OpenGL para el audio: nos permite reproducir sonidos a través de una capa de abstracción. Esa capa nos aísla de las complejidades subyacentes del subsistema de audio. Además, nos permite «renderizar» sonidos en una escena 3D, donde los sonidos pueden colocarse en ubicaciones específicas, atenuarse con la distancia y modificarse según su velocidad (simulando el [efecto Doppler](https://es.wikipedia.org/wiki/Efecto_Doppler)).

Antes de empezar a programar necesitamos presentar los elementos principales involucrados al trabajar con OpenAL, que son:

* Búferes (*Buffers*).
* Fuentes (*Sources*).
* Oyente (*Listener*).

Los búferes almacenan datos de audio, como música o efectos de sonido. Son similares a las texturas en el dominio de OpenGL. OpenAL espera que los datos de audio estén en formato PCM (*Pulse Coded Modulation*, modulación por impulsos codificados), ya sea en mono o en estéreo, por lo que no podemos simplemente volcar archivos MP3 u OGG sin convertirlos primero a PCM.

El siguiente elemento son las fuentes, que representan una ubicación en un espacio 3D (un punto) que emite sonido. Una fuente está asociada a un búfer (solo uno a la vez) y puede definirse mediante los siguientes atributos:

* Una posición, la ubicación de la fuente (coordenadas $x$, $y$ y $z$). Por cierto, OpenAL utiliza un sistema de coordenadas cartesianas de mano derecha al igual que OpenGL, por lo que puedes asumir (para simplificar las cosas) que tus coordenadas del mundo son equivalentes a las del sistema de coordenadas del espacio de sonido.
* Una velocidad, que especifica qué tan rápido se mueve la fuente. Esto se usa para simular el efecto Doppler.
* Una ganancia (*gain*), que se usa para modificar la intensidad del sonido (es como un factor amplificador).

Una fuente tiene atributos adicionales que se mostrarán más adelante al describir el código fuente.

Y por último, pero no menos importante, un oyente, que es donde se supone que deben escucharse los sonidos generados. El oyente representa dónde está colocado el micrófono en una escena de audio 3D para recibir los sonidos. Solo hay un oyente. Por ello, a menudo se dice que el renderizado de audio se realiza desde la perspectiva del oyente. Un oyente comparte algunos atributos, pero tiene otros adicionales como la orientación. La orientación representa hacia dónde está mirando el oyente.

Así pues, una escena 3D de audio está compuesta por un conjunto de fuentes de sonido que emiten sonido y un oyente que los recibe. El sonido final percibido dependerá de la distancia del oyente a las distintas fuentes, su velocidad relativa y los modelos de propagación seleccionados. Las fuentes pueden compartir búferes y reproducir los mismos datos. La siguiente figura muestra una escena 3D de ejemplo con los distintos tipos de elementos involucrados.

![Conceptos de OpenAL](assets/openal_concepts.png)

## Implementación

Para usar OpenAL, lo primero es añadir las dependencias de Maven al `pom.xml` del proyecto. Necesitamos añadir las dependencias tanto en tiempo de compilación como en tiempo de ejecución.

```xml
...
<dependency>
   <groupId>org.lwjgl</groupId>
   <artifactId>lwjgl-openal</artifactId>
   <version>${lwjgl.version}</version>
</dependency>
...
<dependency>
   <groupId>org.lwjgl</groupId>
   <artifactId>lwjgl-openal</artifactId>
   <version>${lwjgl.version}</version>
   <classifier>${native.target}</classifier>
   <scope>runtime</scope>
</dependency>
...
```

Así que empecemos a programar. Crearemos un nuevo paquete con el nombre `org.lwjglb.engine.sound` que alojará todas las clases responsables de gestionar el audio. Empezaremos primero con una clase llamada `SoundBuffer` que representará un búfer de OpenAL. A continuación se muestra un fragmento de la definición de esa clase.

```kotlin
package org.lwjglb.engine.sound

import org.lwjgl.openal.AL10.*
import org.lwjgl.stb.STBVorbis.*
import org.lwjgl.stb.STBVorbisInfo
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import org.lwjgl.system.MemoryUtil.NULL
import java.nio.ShortBuffer

class SoundBuffer(filePath: String) {
    val bufferId: Int = alGenBuffers()

    private var pcm: ShortBuffer? = null

    init {
        STBVorbisInfo.malloc().use { info ->
            val pcmData = readVorbis(filePath, info)
            pcm = pcmData

            // Copiar al búfer
            alBufferData(
                bufferId,
                if (info.channels() == 1) AL_FORMAT_MONO16 else AL_FORMAT_STEREO16,
                pcmData,
                info.sample_rate()
            )
        }
    }

    fun cleanup() {
        alDeleteBuffers(bufferId)
        pcm?.let { MemoryUtil.memFree(it) }
    }

    private fun readVorbis(filePath: String, info: STBVorbisInfo): ShortBuffer {
        MemoryStack.stackPush().use { stack ->
            val error = stack.mallocInt(1)
            val decoder = stb_vorbis_open_filename(filePath, error, null)
            if (decoder == NULL) {
                throw RuntimeException("Failed to open Ogg Vorbis file. Error: ${error.get(0)}")
            }

            stb_vorbis_get_info(decoder, info)

            val channels = info.channels()

            val lengthSamples = stb_vorbis_stream_length_in_samples(decoder)

            val result = MemoryUtil.memAllocShort(lengthSamples * channels)

            result.limit(stb_vorbis_get_samples_short_interleaved(decoder, channels, result) * channels)
            stb_vorbis_close(decoder)

            return result
        }
    }
}
```

El constructor de la clase espera la ruta de un archivo de sonido y crea un nuevo búfer a partir de él. Lo primero que hacemos es crear un búfer de OpenAL con la llamada a `alGenBuffers`. Al final, nuestro búfer de sonido quedará identificado por un entero que actúa como un puntero a los datos que contiene. Una vez creado el búfer, volcamos los datos de audio en él. El constructor espera un archivo en formato OGG, por lo que necesitamos transformarlo a formato PCM. Esto se realiza en el método `readVorbis`.

Las versiones anteriores de LWJGL tenían una clase auxiliar llamada `WaveData` que se usaba para cargar archivos de audio en formato WAV. Esta clase ya no está presente en LWJGL 3. Sin embargo, puedes obtener el código fuente de esa clase y usarlo en tus juegos (probablemente sin requerir ningún cambio).

La clase `SoundBuffer` también proporciona un método `cleanup` para liberar los recursos cuando terminamos de usarla.

Continuemos modelando una fuente de OpenAL, que será implementada por una clase llamada `SoundSource`. La clase se define a continuación.

```kotlin
package org.lwjglb.engine.sound

import org.joml.Vector3f
import org.lwjgl.openal.AL10.*

class SoundSource(loop: Boolean, relative: Boolean) {

    private val sourceId: Int = alGenSources()

    init {
        alSourcei(sourceId, AL_LOOPING, if (loop) AL_TRUE else AL_FALSE)
        alSourcei(sourceId, AL_SOURCE_RELATIVE, if (relative) AL_TRUE else AL_FALSE)
    }

    fun cleanup() {
        stop()
        alDeleteSources(sourceId)
    }

    fun isPlaying(): Boolean {
        return alGetSourcei(sourceId, AL_SOURCE_STATE) == AL_PLAYING
    }

    fun pause() {
        alSourcePause(sourceId)
    }

    fun play() {
        alSourcePlay(sourceId)
    }

    fun setBuffer(bufferId: Int) {
        stop()
        alSourcei(sourceId, AL_BUFFER, bufferId)
    }

    fun setGain(gain: Float) {
        alSourcef(sourceId, AL_GAIN, gain)
    }

    fun setPosition(position: Vector3f) {
        alSource3f(sourceId, AL_POSITION, position.x, position.y, position.z)
    }

    fun stop() {
        alSourceStop(sourceId)
    }
}
```

La clase de fuente de sonido proporciona algunos métodos para configurar su posición, la ganancia y métodos de control para reproducirla, detenerla y pausarla. Ten en cuenta que las acciones de control de sonido se realizan sobre una fuente (no sobre el búfer); recuerda que varias fuentes pueden compartir el mismo búfer. Al igual que en la clase `SoundBuffer`, un `SoundSource` se identifica mediante un identificador, que se utiliza en cada operación. Esta clase también proporciona un método `cleanup` para liberar los recursos reservados. Pero examinemos el constructor. Lo primero que hacemos es crear la fuente con la llamada `alGenSources`. Luego, configuramos algunas propiedades interesantes usando los parámetros del constructor.

El primer parámetro, `loop`, indica si el sonido que se va a reproducir debe estar en modo bucle o no. Por defecto, cuando se invoca una acción de reproducción sobre una fuente, la reproducción se detiene cuando se consumen los datos de audio. Esto está bien para algunos sonidos, pero otros, como la música de fondo, necesitan reproducirse una y otra vez. En lugar de controlar manualmente cuándo se ha detenido el audio y relanzar el proceso de reproducción, simplemente establecemos la propiedad de bucle en verdadero: «`alSourcei(sourceId, AL_LOOPING, AL_TRUE)`».

El otro parámetro, `relative`, controla si la posición de la fuente es relativa al oyente o no. En este caso, cuando establecemos la posición de una fuente, básicamente estamos definiendo la distancia (con un vector) respecto al oyente, no la posición en la escena 3D de OpenAL ni la posición en el mundo. Esto se activa mediante la llamada «`alSourcei(sourceId, AL_SOURCE_RELATIVE, AL_TRUE)`». Pero, ¿para qué podemos usar esto? Esta propiedad es interesante, por ejemplo, para sonidos de fondo que no deberían verse afectados (atenuados) por la distancia al oyente. Piensa, por ejemplo, en música de fondo o en efectos de sonido relacionados con los controles del jugador. Si establecemos estas fuentes como relativas y fijamos su posición en $(0, 0, 0)$, no se atenuarán.

Ahora es el turno del oyente que, sorpresa, se modela mediante una clase llamada `SoundListener`. Aquí está la definición de esa clase.

```kotlin
package org.lwjglb.engine.sound

import org.joml.Vector3f
import org.lwjgl.openal.AL10.*

class SoundListener(position: Vector3f) {

    init {
        alListener3f(AL_POSITION, position.x, position.y, position.z)
        alListener3f(AL_VELOCITY, 0f, 0f, 0f)
    }

    fun setOrientation(at: Vector3f, up: Vector3f) {
        val data = floatArrayOf(at.x, at.y, at.z, up.x, up.y, up.z)
        alListenerfv(AL_ORIENTATION, data)
    }

    fun setPosition(position: Vector3f) {
        alListener3f(AL_POSITION, position.x, position.y, position.z)
    }

    fun setSpeed(speed: Vector3f) {
        alListener3f(AL_VELOCITY, speed.x, speed.y, speed.z)
    }
}
```

Una diferencia que notarás respecto a las clases anteriores es que no hay necesidad de crear un oyente. Siempre habrá un único oyente, así que no hace falta crearlo; ya está ahí para nosotros. Por lo tanto, en el constructor simplemente establecemos su posición inicial. Por la misma razón tampoco hace falta un método `cleanup`. La clase también tiene métodos para establecer la posición y la velocidad del oyente, como en la clase `SoundSource`, pero tenemos un método adicional para cambiar la orientación del oyente. Repasemos en qué consiste la orientación. La orientación del oyente se define mediante dos vectores, el vector «at» y el vector «up», que se muestran en la siguiente figura.

![Vectores at y up del oyente](assets/listener_at_up.png)

El vector «at» apunta básicamente hacia donde está mirando el oyente, y por defecto sus coordenadas son $(0, 0, -1)$. El vector «up» determina qué dirección es arriba para el oyente, y por defecto apunta a $(0, 1, 0)$. Así que las tres componentes de cada uno de esos dos vectores son lo que se pasa en la llamada al método `alListenerfv`. Este método se usa para transferir un conjunto de flotantes (un número variable de flotantes) a una propiedad, en este caso, la orientación.

Antes de continuar, es necesario recalcar algunos conceptos en relación con las velocidades de la fuente y del oyente. La velocidad relativa entre las fuentes y el oyente hará que OpenAL simule el efecto Doppler. Por si no lo sabes, el efecto Doppler es lo que hace que un objeto en movimiento que se acerca a ti parezca emitir en una frecuencia más alta que cuando se aleja. La cuestión es que, simplemente por establecer la velocidad de una fuente o del oyente, OpenAL no actualizará su posición por ti. Usará la velocidad relativa para calcular el efecto Doppler, pero las posiciones no se modificarán. Así que, si quieres simular una fuente o un oyente en movimiento, debes encargarte de actualizar sus posiciones en el bucle del juego.

Ahora que hemos modelado los elementos clave, podemos ponerlos a funcionar; necesitamos inicializar la librería OpenAL, así que crearemos una nueva clase llamada `SoundManager` que se encargará de esto y comienza así:

```kotlin
package org.lwjglb.engine.sound

import org.joml.Vector3f
import org.lwjgl.openal.AL
import org.lwjgl.openal.AL10.alDistanceModel
import org.lwjgl.openal.ALC
import org.lwjgl.openal.ALC10.*
import org.lwjgl.system.MemoryUtil.NULL
import org.lwjglb.engine.scene.Camera
import java.nio.ByteBuffer
import java.nio.IntBuffer

class SoundManager {

    private val soundBufferList: MutableList<SoundBuffer> = ArrayList()
    private val soundSourceMap: MutableMap<String, SoundSource> = HashMap()
    private val context: Long
    private val device: Long
    var listener: SoundListener? = null

    init {
        device = alcOpenDevice(null as ByteBuffer?)
        if (device == NULL) {
            throw IllegalStateException("Failed to open the default OpenAL device.")
        }
        val deviceCaps = ALC.createCapabilities(device)
        context = alcCreateContext(device, null as IntBuffer?)
        if (context == NULL) {
            throw IllegalStateException("Failed to create OpenAL context.")
        }
        alcMakeContextCurrent(context)
        AL.createCapabilities(deviceCaps)
    }
    ...
}
```

Esta clase mantiene referencias a las instancias de `SoundBuffer` y `SoundSource` para hacer un seguimiento de ellas y liberarlas adecuadamente más adelante. Los `SoundBuffer` se almacenan en una `List`, pero los `SoundSource` se almacenan en un `Map` para poder recuperarlos por un nombre. El constructor inicializa el subsistema de OpenAL:

* Abre el dispositivo por defecto.
* Crea las capacidades para ese dispositivo.
* Crea un contexto de sonido, similar al de OpenGL, y lo establece como el actual.

La clase `SoundManager` define métodos para añadir fuentes y búferes de sonido, así como un método `cleanup` para liberar todos los recursos:

```kotlin
class SoundManager {
    ...
    fun addSoundBuffer(soundBuffer: SoundBuffer) {
        soundBufferList.add(soundBuffer)
    }

    fun addSoundSource(name: String, soundSource: SoundSource) {
        soundSourceMap[name] = soundSource
    }

    fun cleanup() {
        soundSourceMap.values.forEach { it.cleanup() }
        soundSourceMap.clear()
        soundBufferList.forEach { it.cleanup() }
        soundBufferList.clear()
        if (context != NULL) {
            alcDestroyContext(context)
        }
        if (device != NULL) {
            alcCloseDevice(device)
        }
    }
    ...
}
```

También proporciona métodos para gestionar las fuentes y el método `playSoundSource` para activar un sonido usando su nombre (mientras que el oyente se gestiona mediante la propiedad `listener`):

```kotlin
class SoundManager {
    ...
    fun getSoundSource(name: String): SoundSource? {
        return soundSourceMap[name]
    }

    fun playSoundSource(name: String) {
        val soundSource = soundSourceMap[name]
        if (soundSource != null && !soundSource.isPlaying()) {
            soundSource.play()
        }
    }

    fun removeSoundSource(name: String) {
        soundSourceMap.remove(name)
    }

    fun setAttenuationModel(model: Int) {
        alDistanceModel(model)
    }
    ...
}
```

La clase `SoundManager` también tiene un método para actualizar la orientación del oyente dada la posición de una cámara. En nuestro caso, el oyente se colocará donde esté la cámara. Entonces, dada la información de posición y rotación de la cámara, ¿cómo calculamos los vectores «at» y «up»? La respuesta es usando la matriz de vista asociada a la cámara. Necesitamos transformar los vectores «at» $(0, 0, -1)$ y «up» $(0, 1, 0)$ teniendo en cuenta la rotación de la cámara. Sea `cameraMatrix` la matriz de vista asociada a la cámara. El código para lograrlo es:

```kotlin
class SoundManager {
    ...
    fun updateListenerPosition(camera: Camera) {
        val viewMatrix = camera.viewMatrix
        listener?.setPosition(camera.position)
        val at = Vector3f()
        viewMatrix.positiveZ(at).negate()
        val up = Vector3f()
        viewMatrix.positiveY(up)
        listener?.setOrientation(at, up)
    }
    ...
}
```

El código anterior es equivalente a la explicación descrita previamente; es simplemente un enfoque más eficiente. Utiliza un método más rápido, disponible en la librería [JOML](https://github.com/JOML-CI/JOML), que no necesita calcular la matriz inversa completa pero logra los mismos resultados. Este método fue proporcionado por el [autor de JOML](https://github.com/httpdigest) en un foro de LWJGL, así que puedes consultar más detalles [allí](http://forum.lwjgl.org/index.php?topic=6080.0). Si revisas el código fuente verás que la clase `SoundManager` calcula su propia copia de la matriz de vista.

Y eso es todo. Ya tenemos toda la infraestructura que necesitamos para reproducir sonidos. Solo tenemos que usarla en la clase `Main`, donde configuramos un sonido de fondo y un sonido específico que se activa en un fotograma de animación concreto con su intensidad relativa a la posición del oyente:

```kotlin
fun main() {
    ...
    val gameEng = Engine("chapter-16", opts, main)
    ...
}

class Main : IAppLogic {
    ...
    private lateinit var playerSoundSource: SoundSource
    private lateinit var soundMgr: SoundManager

    override fun cleanup() {
        soundMgr.cleanup()
    }

    override fun init(window: Window, scene: Scene, render: Render) {
        ...
        lightAngle = 45f
        initSounds(bobEntity.position, camera)
    }

    private fun initSounds(position: Vector3f, camera: Camera) {
        soundMgr = SoundManager()
        soundMgr.setAttenuationModel(AL11.AL_EXPONENT_DISTANCE)
        soundMgr.listener = SoundListener(camera.position)

        var buffer = SoundBuffer("resources/sounds/creak1.ogg")
        soundMgr.addSoundBuffer(buffer)
        playerSoundSource = SoundSource(loop = false, relative = false)
        playerSoundSource.setPosition(position)
        playerSoundSource.setBuffer(buffer.bufferId)
        soundMgr.addSoundSource("CREAK", playerSoundSource)

        buffer = SoundBuffer("resources/sounds/woo_scary.ogg")
        soundMgr.addSoundBuffer(buffer)
        val source = SoundSource(loop = true, relative = true)
        source.setBuffer(buffer.bufferId)
        soundMgr.addSoundSource("MUSIC", source)
        source.play()
    }

    override fun input(window: Window, scene: Scene, diffTimeMillis: Long, inputConsumed: Boolean) {
        ...
        soundMgr.updateListenerPosition(camera)
    }

    override fun update(window: Window, scene: Scene, diffTimeMillis: Long) {
        animationData.nextFrame()
        if (animationData.currentFrameIdx == 45) {
            playerSoundSource.play()
        }
    }
}
```

Una nota final. OpenAL también te permite cambiar el modelo de atenuación usando `alDistanceModel` y pasando el modelo que desees (`AL11.AL_EXPONENT_DISTANCE`, `AL_EXPONENT_DISTANCE_CLAMP`, etc.). Puedes experimentar con ellos y comprobar los resultados.

[Siguiente capítulo](../chapter-17/chapter-17.md)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-16) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-16)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
