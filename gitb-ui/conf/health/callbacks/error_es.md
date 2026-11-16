Las devoluciones de llamada del motor de pruebas **no funcionan correctamente**. La comprobación del motor de pruebas `gitb-srv` ha notificado el siguiente error:
```
%s
```

#### ¿Cuál es el impacto?

Mientras el componente `gitb-srv` esté caído:
* Los usuarios no podrán **iniciar sesiones de prueba**.
* Los administradores no podrán **ver las definiciones de los casos de prueba**.

#### ¿Cómo solucionarlo?

Para resolver este problema, siga los pasos siguientes en orden:
1. Asegúrese de que `gitb-srv` está en funcionamiento.
2. Compruebe su configuración de red interna para asegurarse de que nada bloquea el acceso entre `gitb-ui` y `gitb-srv`.

Para más información, puede consultar la [guía de instalación en producción](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
