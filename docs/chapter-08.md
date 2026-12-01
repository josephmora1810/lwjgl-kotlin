# Capítulo 08 - Cámara

En este capítulo aprenderemos cómo movernos dentro de una escena 3D renderizada. Esta capacidad es como tener una cámara que puede desplazarse por el mundo 3D y, de hecho, ese es el término que se utiliza para referirse a ella.

Puedes encontrar el código fuente completo de este capítulo [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-08).

## Introducción a la cámara

Si intentas buscar funciones específicas de cámara en OpenGL, descubrirás que no existe el concepto de cámara o, dicho de otro modo, la cámara está siempre fija, centrada en la posición (0, 0, 0) en el centro de la pantalla. Así que lo que haremos es una simulación que nos dé la impresión de que tenemos una cámara capaz de moverse dentro de la escena 3D. ¿Cómo logramos esto? Bueno, si no podemos mover la cámara, entonces debemos mover a la vez todos los objetos contenidos en nuestro espacio 3D. En otras palabras, si no podemos mover una cámara, moveremos el mundo entero.

Por lo tanto, supongamos que nos gustaría mover la posición de la cámara a lo largo del eje z desde una posición inicial (Cx, Cy, Cz) hasta una posición (Cx, Cy, Cz+dz) para acercarnos al objeto, el cual está colocado en las coordenadas (Ox, Oy, Oz).

![Movimiento de la cámara](assets/camera_movement.png)

Lo que realmente haremos será mover el objeto (de hecho, todos los objetos de nuestro espacio 3D) en la dirección opuesta a la que debería moverse la cámara. Piensa en ello como si los objetos estuvieran colocados sobre una cinta de correr.

![Movimiento real](assets/actual_movement.png)

Una cámara puede desplazarse a lo largo de los tres ejes (x, y y z) y también puede rotar alrededor de ellos (alabeo o *roll*, cabeceo o *pitch* y guiñada o *yaw*).

![Alabeo, cabeceo y guiñada](assets/roll_pitch_yaw.png)

Así que, básicamente, lo que debemos hacer es poder mover y rotar todos los objetos de nuestro mundo 3D. ¿Cómo vamos a hacerlo? La respuesta es aplicar otra transformación que traslade todos los vértices de todos los objetos en la dirección opuesta al movimiento de la cámara, y que los rote de acuerdo con la rotación de la cámara. Esto se hará, por supuesto, con otra matriz, la llamada matriz de vista (*view matrix*). Esta matriz realizará primero la traslación y luego la rotación a lo largo de los ejes.

Veamos cómo podemos construir esa matriz. Si recuerdas del capítulo de transformaciones, nuestra ecuación de transformación era así:

$$
\begin{array}{lcl} Transf & = & \lbrack ProjMatrix \rbrack \cdot \lbrack TranslationMatrix \rbrack \cdot \lbrack RotationMatrix \rbrack \cdot \lbrack ScaleMatrix \rbrack \\ & = & \lbrack ProjMatrix \rbrack \cdot \lbrack WorldMatrix \rbrack \end{array}
$$

La matriz de vista debe aplicarse antes de multiplicar por la matriz de proyección, por lo que nuestra ecuación ahora debería quedar así:

$$
\begin{array}{lcl} Transf & = & \lbrack ProjMatrix \rbrack \cdot \lbrack ViewMatrix \rbrack \cdot \lbrack TranslationMatrix \rbrack \cdot \lbrack RotationMatrix \rbrack \cdot \lbrack ScaleMatrix \rbrack \\ & = & \lbrack ProjMatrix \rbrack \cdot \lbrack ViewMatrix \rbrack \cdot \lbrack WorldMatrix \rbrack \end{array}
$$

## Implementación de la cámara

Empecemos a modificar nuestro código para dar soporte a una cámara. En primer lugar, crearemos una nueva clase llamada `Camera` que mantendrá el estado de posición y rotación de nuestra cámara, así como su matriz de vista. La clase se define de la siguiente manera:

```kotlin
package org.lwjglb.engine.scene

import org.joml.Matrix4f
import org.joml.Vector2f
import org.joml.Vector3f

class Camera {

    private val direction = Vector3f()
    val position = Vector3f()
    private val right = Vector3f()
    private val rotation = Vector2f()
    private val up = Vector3f()
    val viewMatrix = Matrix4f()

    fun addRotation(x: Float, y: Float) {
        rotation.add(x, y)
        recalculate()
    }

    fun moveBackwards(inc: Float) {
        viewMatrix.positiveZ(direction).negate().mul(inc)
        position.sub(direction)
        recalculate()
    }

    fun moveDown(inc: Float) {
        viewMatrix.positiveY(up).mul(inc)
        position.sub(up)
        recalculate()
    }

    fun moveForward(inc: Float) {
        viewMatrix.positiveZ(direction).negate().mul(inc)
        position.add(direction)
        recalculate()
    }

    fun moveLeft(inc: Float) {
        viewMatrix.positiveX(right).mul(inc)
        position.sub(right)
        recalculate()
    }

    fun moveRight(inc: Float) {
        viewMatrix.positiveX(right).mul(inc)
        position.add(right)
        recalculate()
    }

    fun moveUp(inc: Float) {
        viewMatrix.positiveY(up).mul(inc)
        position.add(up)
        recalculate()
    }

    private fun recalculate() {
        viewMatrix.identity()
            .rotateX(rotation.x)
            .rotateY(rotation.y)
            .translate(-position.x, -position.y, -position.z)
    }

    fun setPosition(x: Float, y: Float, z: Float) {
        position.set(x, y, z)
        recalculate()
    }

    fun setRotation(x: Float, y: Float) {
        rotation.set(x, y)
        recalculate()
    }
}
```

Como puedes ver, además de la rotación y la posición, definimos algunos vectores para determinar las direcciones hacia adelante (*forward*), arriba (*up*) y derecha (*right*). Esto se debe a que estamos implementando una cámara con movimiento libre en el espacio. Si nos movemos después de cualquier rotación, queremos movernos en la dirección hacia la que apunta la cámara, no a lo largo de un eje predefinido. Necesitamos obtener esos vectores para calcular dónde se ubicará la siguiente posición. Al final, el estado de la cámara se almacena en una matriz de 4x4, la matriz de vista. Cada vez que cambiemos la posición o la rotación, debemos actualizarla. Como puedes observar, al actualizar la matriz de vista, primero debemos realizar la rotación y luego la traslación. Si hiciéramos lo contrario, no estaríamos rotando alrededor de la posición de la cámara, sino alrededor del origen de coordenadas.

La clase `Camera` también proporciona métodos para actualizar la posición al moverse hacia adelante, hacia arriba o hacia la derecha. En estos métodos, la matriz de vista se utiliza para calcular hacia dónde deben apuntar las direcciones adelante, arriba o derecha según el estado actual, y actualiza la posición en consecuencia. Usamos la fantástica biblioteca JOML para realizar estos cálculos por nosotros manteniendo el código bastante simple.

## Uso de la cámara

Almacenaremos una instancia de `Camera` en la clase `Scene`, así que vayamos con los cambios:

```kotlin
class Scene(width: Int, height: Int) {
    ...
    val camera: Camera = Camera()
    ...
}
```

Sería agradable controlar la cámara con nuestro ratón. Para ello, crearemos una nueva clase que gestione los eventos del ratón de modo que podamos usarlos para actualizar la rotación de la cámara. Aquí tienes el código de esa clase.

```kotlin
package org.lwjglb.engine

import org.joml.Vector2f
import org.lwjgl.glfw.GLFW.*

class MouseInput(windowHandle: Long) {

    val currentPos = Vector2f()
    val displVec = Vector2f()
    private var inWindow = false
    var isLeftButtonPressed = false
        private set
    private val previousPos = Vector2f(-1f, -1f)
    var isRightButtonPressed = false
        private set

    init {
        glfwSetCursorPosCallback(windowHandle) { _, xpos, ypos ->
            currentPos.x = xpos.toFloat()
            currentPos.y = ypos.toFloat()
        }
        glfwSetCursorEnterCallback(windowHandle) { _, entered ->
            inWindow = entered
        }
        glfwSetMouseButtonCallback(windowHandle) { _, button, action, _ ->
            isLeftButtonPressed = button == GLFW_MOUSE_BUTTON_1 && action == GLFW_PRESS
            isRightButtonPressed = button == GLFW_MOUSE_BUTTON_2 && action == GLFW_PRESS
        }
    }

    fun input() {
        displVec.x = 0f
        displVec.y = 0f
        if (previousPos.x > 0 && previousPos.y > 0 && inWindow) {
            val deltax = currentPos.x - previousPos.x
            val deltay = currentPos.y - previousPos.y
            val rotateX = deltax != 0f
            val rotateY = deltay != 0f
            if (rotateX) {
                displVec.y = deltax
            }
            if (rotateY) {
                displVec.x = deltay
            }
        }
        previousPos.x = currentPos.x
        previousPos.y = currentPos.y
    }
}
```

La clase `MouseInput`, en su bloque de inicialización, registra un conjunto de *callbacks* para procesar los eventos del ratón:

* `glfwSetCursorPosCallback`: Registra un *callback* que se invocará cuando se mueva el ratón.
* `glfwSetCursorEnterCallback`: Registra un *callback* que se invocará cuando el ratón entre en nuestra ventana. Seguiremos recibiendo eventos del ratón incluso si el ratón no está dentro de nuestra ventana. Usamos este *callback* para saber cuándo está el ratón dentro de nuestra ventana.
* `glfwSetMouseButtonCallback`: Registra un *callback* que se invocará cuando se pulse un botón del ratón.

La clase `MouseInput` proporciona un método `input` que debe llamarse cuando se procese la entrada del juego. Este método calcula el desplazamiento del ratón respecto a la posición anterior y lo almacena en la variable `displVec` para que nuestro juego pueda utilizarlo.

La clase `MouseInput` se instanciará en nuestra clase `Window`, la cual también expondrá una propiedad para devolver su instancia.

```kotlin
class Window(title: String, opts: WindowOptions, resizeFunc: Callable<Void>) {
    ...
    val mouseInput: MouseInput
    ...
    init {
        ...
        mouseInput = MouseInput(windowHandle)
    }
    ...
}
```

En la clase `Engine`, consumiremos la entrada del ratón al gestionar la entrada habitual:

```kotlin
class Engine(...) {
    ...
    private fun run() {
        ...
            if (targetFps <= 0 || deltaFps >= 1) {
                window.mouseInput.input()
                appLogic.input(window, scene, now - initialTime)
            }
        ...
    }
    ...
}
```

Ahora podemos modificar el *vertex shader* para usar la matriz de vista de `Camera`, la cual, como puedes imaginar, se pasará como un *uniform*.

```glsl
#version 330

layout (location=0) in vec3 position;
layout (location=1) in vec2 texCoord;

out vec2 outTextCoord;

uniform mat4 projectionMatrix;
uniform mat4 viewMatrix;
uniform mat4 modelMatrix;

void main()
{
    gl_Position = projectionMatrix * viewMatrix * modelMatrix * vec4(position, 1.0);
    outTextCoord = texCoord;
}
```

Así que el siguiente paso es crear adecuadamente el *uniform* en la clase `SceneRender` y actualizar su valor en cada llamada a `render`:

```kotlin
class SceneRender {
    ...
    private fun createUniforms() {
        ...
        uniformsMap.createUniform("viewMatrix")
        ...
    }
    ...
    fun render(scene: Scene) {
        ...
        uniformsMap.setUniform("projectionMatrix", scene.projection.projMatrix)
        uniformsMap.setUniform("viewMatrix", scene.camera.viewMatrix)
        ...
    }
}
```

Y eso es todo, nuestro código base ya soporta el concepto de cámara. Ahora necesitamos usarla. Podemos cambiar la forma en que gestionamos la entrada y actualizar la cámara. Estableceremos los siguientes controles:

* Teclas "A" y "D" para mover la cámara hacia la izquierda y hacia la derecha (eje x), respectivamente.
* Teclas "W" y "S" para mover la cámara hacia adelante y hacia atrás (eje z), respectivamente.
* Teclas "Z" y "X" para mover la cámara hacia arriba y hacia abajo (eje y), respectivamente.

Usaremos la posición del ratón para rotar la cámara a lo largo de los ejes x e y cuando se mantenga pulsado el botón derecho del ratón.

Ahora estamos listos para actualizar nuestra clase `Main` para procesar la entrada del teclado y del ratón.

```kotlin
class Main : IAppLogic {

    companion object {
        private const val MOUSE_SENSITIVITY = 0.1f
        private const val MOVEMENT_SPEED = 0.005f
    }
    ...

    override fun input(window: Window, scene: Scene, diffTimeMillis: Long) {
        val move = diffTimeMillis * MOVEMENT_SPEED
        val camera = scene.camera
        if (window.isKeyPressed(GLFW_KEY_W)) {
            camera.moveForward(move)
        } else if (window.isKeyPressed(GLFW_KEY_S)) {
            camera.moveBackwards(move)
        }
        if (window.isKeyPressed(GLFW_KEY_A)) {
            camera.moveLeft(move)
        } else if (window.isKeyPressed(GLFW_KEY_D)) {
            camera.moveRight(move)
        }
        if (window.isKeyPressed(GLFW_KEY_UP)) {
            camera.moveUp(move)
        } else if (window.isKeyPressed(GLFW_KEY_DOWN)) {
            camera.moveDown(move)
        }

        val mouseInput = window.mouseInput
        if (mouseInput.isRightButtonPressed) {
            val displVec = mouseInput.displVec
            camera.addRotation(
                Math.toRadians((-displVec.x * MOUSE_SENSITIVITY).toDouble()).toFloat(),
                Math.toRadians((-displVec.y * MOUSE_SENSITIVITY).toDouble()).toFloat()
            )
        }
    }
    ...
}

fun main() {
    ...
    val gameEng = Engine("chapter-08", Window.WindowOptions(), main)
    ...
}
```

[Siguiente capítulo](../chapter-09/chapter-09.md)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-08) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-08)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
