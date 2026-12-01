# Apéndice A - Depuración en OpenGL

Depurar un programa de OpenGL puede ser una tarea abrumadora. La mayoría de las veces terminas con una pantalla negra y no tienes forma de saber qué está ocurriendo. Para aliviar este problema podemos utilizar algunas herramientas existentes que nos proporcionarán más información sobre el proceso de renderizado.

En este anexo describiremos cómo usar la herramienta [RenderDoc](https://renderdoc.org/) para depurar nuestros programas de LWJGL. RenderDoc es una herramienta de depuración gráfica que puede utilizarse con Direct3D, Vulkan y OpenGL. En el caso de OpenGL, solo soporta el perfil core desde la versión 3.2 hasta la 4.5.

Así que empecemos. Necesitas descargar e instalar la versión de RenderDoc para tu sistema operativo. Una vez instalada, al iniciarla verás algo similar a esto.

![RenderDoc](assets/renderdoc.png)

El primer paso es configurar RenderDoc para ejecutar y monitorear nuestros ejemplos. En la pestaña “Capture Executable” debemos configurar los siguientes parámetros:

* **Executable path**: En nuestro caso, esto debe apuntar al lanzador de la JVM (por ejemplo, “C:\Program Files\Java\jdk-XX\bin\java.exe”).
* **Working Directory**: Este es el directorio de trabajo que se configurará para tu programa. En nuestro caso, debe apuntar al directorio `target` donde Maven deja el resultado. Al configurarlo de esta manera, se podrán encontrar las dependencias (por ejemplo, "D:/Projects/booksamples/chapter-18/target").
* **Command line arguments**: Aquí irán los argumentos necesarios para que la JVM ejecute nuestro ejemplo. En nuestro caso, simplemente pasar el jar que se va a ejecutar (por ejemplo, “-jar chapter-18-1.0.jar”).

![Argumentos de ejecución](assets/exec_arguments.png)

Hay muchas otras opciones en esta pestaña para configurar las opciones de captura. Puedes consultar su propósito en la [documentación de RenderDoc](https://renderdoc.org/docs/index.html). Una vez que todo esté configurado, puedes ejecutar tu programa haciendo clic en el botón “Launch”. Verás algo como esto:

![Ejemplo](assets/sample.png)

Una vez lanzado el proceso, verás que se ha añadido una nueva pestaña llamada “java \[PID XXXX]” (donde el número XXXX representa el PID, el identificador de proceso, del proceso de Java).

![Proceso de Java](assets/java_process.png)

Desde esa pestaña puedes capturar el estado de tu programa presionando el botón “Trigger capture”. Una vez que se haya generado una captura, verás una pequeña miniatura en esa misma pestaña.

![Captura](assets/capture.png)

Si haces doble clic sobre esa captura, se cargarán todos los datos recopilados y podrás comenzar a inspeccionarlos. El panel “Event Browser” se rellenará con todas las llamadas relevantes de OpenGL ejecutadas durante un ciclo de renderizado.

![Explorador de eventos](assets/event_browser.png)

Puedes ver los siguientes eventos:

* Tres pases de profundidad para las sombras en cascada.
* El pase de geometría. Si haces clic sobre un evento `glDrawElements` y seleccionas la pestaña “Mesh”, puedes ver la malla que se dibujó, así como su entrada y salida para el vertex shader.
* El pase de iluminación.

También puedes ver las texturas de entrada utilizadas para esa operación de dibujo (haciendo clic en la pestaña “Texture Viewer”).

![Texturas de entrada](assets/texture_inputs.png)

En el panel central puedes ver la salida, y en el panel derecho puedes ver la lista de texturas utilizadas como entrada. También puedes ver las texturas de salida una por una. Esto resulta muy ilustrativo para mostrar cómo funciona el sombreado diferido (*deferred shading*).

![Texturas de salida](assets/texture_outputs.png)

Como puedes ver, esta herramienta proporciona información valiosa sobre lo que está sucediendo durante el renderizado. Puede ahorrar un tiempo precioso al depurar problemas de renderizado. Incluso puede mostrar información sobre los shaders utilizados en el pipeline de renderizado.

![Estado del pipeline](assets/pipeline_state.png)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([apéndice original](https://ahbejarano.gitbook.io/lwjglgamedev/appendix-a) · [código Java original del libro](https://github.com/lwjglgamedev/lwjglbook)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
