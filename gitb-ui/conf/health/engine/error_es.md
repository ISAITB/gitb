Las comunicaciones con el motor de pruebas **no funcionan correctamente**. Esto significa que los componentes `gitb-ui` y `gitb-srv` no pueden comunicarse entre sí. Las pruebas realizadas y los errores notificados se enumeran a continuación.

**Prueba 1:** Acceso desde `gitb-ui` a `gitb-srv` - **%s**
```
%s
```

**Prueba 2:** Acceso desde `gitb-srv` a `gitb-ui` (actualizaciones del estado de la sesión) - **%s**
```
%s
```

**Prueba 3:** Acceso desde `gitb-srv` a `gitb-ui` (búsqueda de recursos) - **%s**
```
%s
```

#### ¿Cuál es el impacto?

Si la comunicación entre `gitb-ui` y `gitb-srv` está interrumpida, esto significa que:
* Los usuarios no podrán **iniciar sesiones de prueba**.
* Los administradores no podrán **ver las definiciones de los casos de prueba**.

#### ¿Cómo solucionarlo?

Para resolver este problema, siga los pasos siguientes en orden:
1. Asegúrese de que `gitb-srv` está en funcionamiento.
2. Si ha definido una [raíz de contexto personalizada](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui) para `gitb-ui` mediante la variable `WEB_CONTEXT_ROOT`, asegúrese de que el `REPOSITORY_ROOT_URL` de `gitb-srv` esté configurado en consecuencia. Actualmente se han establecido respectivamente como `%s` y `%s`.
3. Asegúrese de que las variables `HMAC_KEY` de `gitb-ui` y de `gitb-srv` coincidan. Actualmente %s.
4. Compruebe su configuración de red interna para asegurarse de que nada bloquea el acceso entre `gitb-ui` y `gitb-srv`.

Para más información, puede consultar la [guía de instalación en producción](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
