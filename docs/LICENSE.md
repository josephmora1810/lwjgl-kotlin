# Licencias y Atribución de la Documentación (`docs/`)

Esta carpeta (`docs/`) contiene una **traducción al español y adaptación a Kotlin** del libro en línea ***3D Game Development with LWJGL 3***, escrito originalmente por **Antonio Hernández Bejarano**.

---

## 1. Obra original y autoría

- **Título original:** *3D Game Development with LWJGL 3*
- **Autor original:** Antonio Hernández Bejarano
- **Libro en línea:** https://ahbejarano.gitbook.io/lwjglgamedev/
- **Repositorio del contenido del libro:** https://github.com/lwjglgamedev/lwjglbook-bookcontents
- **Repositorio del código fuente Java original:** https://github.com/lwjglgamedev/lwjglbook

---

## 2. Licencias aplicables a `docs/`

El libro original combina dos licencias abiertas según el tipo de contenido:

### A. Texto explicativo, diagramas e imágenes (`docs/*.md` y `docs/assets/*`)
Licenciado bajo **Creative Commons Atribución-CompartirIgual 4.0 Internacional (CC BY-SA 4.0)**.

- **Resumen de la licencia:** https://creativecommons.org/licenses/by-sa/4.0/deed.es
- **Texto legal completo (ES):** https://creativecommons.org/licenses/by-sa/4.0/legalcode.es
- **Texto legal (EN):** https://creativecommons.org/licenses/by-sa/4.0/

Bajo esta licencia puedes copiar, redistribuir, traducir y adaptar el material (incluyendo en repositorios públicos de GitHub), siempre que cumplas con:
1. **Atribución:** Dar crédito adecuado al autor original (**Antonio Hernández Bejarano**), incluir enlaces a la obra original y a la licencia, e indicar los cambios realizados.
2. **CompartirIgual (*ShareAlike*):** Si traduces, adaptas o transformas el material, debes distribuir tus contribuciones derivadas bajo esta **misma licencia CC BY-SA 4.0**.
3. **Sin respaldo implícito:** No debes sugerir que el autor original respalda o avala este repositorio derivado.

### B. Fragmentos de código de ejemplo
Los fragmentos de código fuente del libro original están licenciados bajo la licencia **Apache License 2.0**:

- **Texto de la licencia:** https://www.apache.org/licenses/LICENSE-2.0
- **Repositorio original (Java):** https://github.com/lwjglgamedev/lwjglbook

---

## 3. Declaración de cambios realizados

Respecto a la obra original de Antonio Hernández Bejarano:
- Se tradujo íntegramente el texto explicativo y el índice del inglés al español.
- Se adaptaron los bloques de código de ejemplo de **Java** a **Kotlin** idiomático sobre la JVM (conservando los nombres de paquetes `org.lwjglb.*`, clases, métodos y estructura del libro para facilitar la referencia cruzada con el repositorio Java original).
- Se descargaron localmente y organizaron en `docs/assets/` las imágenes y diagramas originales del libro.
- Se mantuvieron los shaders GLSL, archivos de configuración y comandos manteniendo comentarios traducidos al español.

---

## 4. Alcance respecto al resto del repositorio

La licencia **CC BY-SA 4.0** descrita en este documento aplica **exclusivamente al contenido derivado dentro de `docs/`** (los capítulos traducidos y sus imágenes en `docs/assets/`). El código propio del videojuego desarrollado de forma independiente fuera de `docs/` (como `src/`) no es una obra derivada del texto del libro y no queda sujeto a la cláusula *ShareAlike* del material textual.
