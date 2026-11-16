El servicio personalizado %s con el identificador `%s` **no funciona correctamente**. La comprobación del servicio ha notificado el siguiente error:
```
%s
```

#### ¿Cuál es el impacto?

Si este servicio de prueba se utiliza activamente en los casos de prueba como manejador de los pasos de prueba correspondientes, estos pasos fallarán. Para determinar dónde se utiliza este servicio, busque los pasos %s que definan `$DOMAIN{%s}` como atributo `handler`.

#### ¿Cómo solucionarlo?

Para resolver este problema:
1. Asegúrese de que el servicio es accesible en `%s`.
2. Asegúrese de que está implementada la operación `getModuleDefinition()` del servicio.

Si este servicio no se utiliza en las pruebas o se prevé que esté fuera de servicio, debería marcarlo como **no supervisado**. Esto puede hacerse al [editar la información del servicio](https://www.itb.ec.europa.eu/docs/itb-ta/latest/domainDashboard/index.html#test-services). Para más información sobre la operación `getModuleDefinition()` utilizada para la comprobación del estado, consulte la [documentación de los servicios de prueba GITB](https://www.itb.ec.europa.eu/docs/services/latest/index.html).
