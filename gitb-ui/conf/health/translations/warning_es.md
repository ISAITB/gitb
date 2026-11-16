Se han detectado problemas en las traducciones del **idioma predeterminado** y de los **idiomas disponibles** (los idiomas utilizados por los usuarios):

%s
#### ¿Cuál es el impacto?

Test Bed sigue funcionando siempre, ya que los problemas se gestionan recurriendo a otros textos:

- **Textos con errores** (por ejemplo, marcadores de posición o marcado no válidos) no se utilizan. Se usa en su lugar el texto integrado o, en el caso de un idioma añadido por un administrador, el texto del idioma predeterminado.
- **Textos que faltan** de un idioma añadido por un administrador se toman del idioma predeterminado.
- **Textos reemplazados con un texto predeterminado modificado** pueden no encajar ya con el nuevo texto predeterminado y deben revisarse.
- **Textos para claves desconocidas** no son utilizados por Test Bed y pueden eliminarse.

#### ¿Cómo solucionarlo?

Para revisar las traducciones de un idioma, vaya a la sección **Idiomas** de la [pantalla de administración del sistema](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings). Seleccione el idioma para ver los textos que requieren atención, descargue el archivo con los textos que ha proporcionado, corríjalo y vuelva a subirlo. Al subir el archivo revisado también se elimina la indicación de que ha cambiado un texto predeterminado.
