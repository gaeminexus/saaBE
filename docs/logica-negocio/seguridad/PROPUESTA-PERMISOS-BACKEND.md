# Propuesta: validar permisos por acción en el backend

Fecha: 2026-12-29 · Autor: agente BACKEND de lap-saa-1 · Estado: **SOLO LECTURA, el plan se detiene en el punto 1**

> **Conclusión:** hoy el backend **no puede saber de forma confiable quién llama**. Eso es lo que pidió el árbitro reportar y detenerse.
> Los puntos 2 a 4 (anotación, costo, procesos internos, riesgos, estimación) **no se desarrollan** hasta que se decida cómo se autentica cada request.
> Al final (§4) va solo el prerrequisito mínimo y una estimación **de ese prerrequisito**, no del plan completo.

## 1. ¿Cómo sabe hoy el backend quién llama?

### 1.1 Lo verificado (código leído)

| Hecho | Dónde |
|---|---|
| El login es un **GET con usuario y clave en la URL**: `GET /rest/usro/validaUsuario/{usuario}/{clave}`. Devuelve el texto `OK` (o un mensaje de error). **No emite token, cookie ni sesión.** | `UsuarioRest.java:83`, `UsuarioDaoServiceImpl.validaUsuario` → SP `scp.pc_prmt_gnrl.pr_vlda_usro_clve` |
| El «token» del FE es **la cadena literal `OK`**: `sessionStorage.setItem('token', result)` con `result === 'OK'`. Todos los usuarios tienen el mismo token. | `login.component.ts:196-197` |
| El FE **no manda ningún header de identidad**. Solo hay dos interceptores y ninguno agrega headers: `sesionInterceptor` (si no hay `username` en storage, cancela el POST/PUT/DELETE **en el navegador**) y `loadingInterceptor`. | `app.config.ts:42`, `sesion.interceptor.ts` |
| Identidad del FE = `username` / `idUsuario` / `idSucursal` en `sessionStorage` y `localStorage`. Los endpoints de escritura reciben el usuario **en el body** (campo `usuario`, `usuarioRegistro`…) o como parámetro de ruta. | `usuario-sesion.ts` |
| En el BE **no hay ningún filtro de autenticación** para `/rest`. Los únicos `ContainerRequestFilter`/`ContainerResponseFilter` son: `MensajeErrorJsonFilter` (envuelve errores), `ClaveMovilFilter` (solo `/movil`, clave de servicio compartida en `X-Movil-Key`; no identifica usuario). | `src/main/java/com/saa/ws` |
| No hay `web.xml`, ni `<security-constraint>`, ni `jboss-web.xml` con dominio de seguridad. Solo `beans.xml` y `jboss-deployment-structure.xml`. | `src/main/webapp/WEB-INF` |
| CORS abierto: `Access-Control-Allow-Origin: *`. | `config/standalone-cors.cli` |
| `verificaPermiso/{empresa}/{usuario}/{permiso}` recibe **el usuario como parámetro**: cualquiera puede preguntar por el permiso de otro usuario o poner el id de un usuario con todos los permisos. | `UsuarioRest.java:118` |
| Magnitud: 442 clases REST, 1.886 métodos `@POST/@PUT/@DELETE` y 1.208 `@GET`. | `grep` sobre `ws/` |

### 1.2 Consecuencia

- No existe un usuario ni una empresa **confiables** en el request: solo lo que el cliente decide mandar. Quien llame con `curl` puede escribir cualquier `usuario` en el body y ejecutar cualquier POST/PUT/DELETE; ni siquiera necesita haber pasado por el login.
- Un `ContainerRequestFilter` que llame al SP **no tiene de dónde sacar el usuario** salvo del propio body/URL (que el cliente falsifica) o de un header que hoy nadie manda. Validar permisos así sería **seguridad decorativa**: bloquearía los botones del FE, igual que hoy, pero no pararía a nadie que quiera saltarse el FE.
- Hay un antecedente en el propio BE: `NovedadNominaServiceImpl.exigePermisoDeAprobar` (RRHH #20) ya verifica en servidor, resolviendo `idUsuario` desde el nombre que **viene en el body** (`usuarioValidacionService.idPorNombre(usuario)`). Sirve contra un descuido del FE, **no** contra un cliente que miente: es el mismo límite.
- Además, la clave viaja en la URL de un GET: queda en logs de acceso de WildFly y de cualquier proxy.

### 1.3 Qué NO verifiqué

- Si hay un proxy/balanceador delante del WildFly que agregue autenticación (por ejemplo, firewall a la intranet, como dice el contrato del móvil). Es defensa de red, no identifica usuario.
- Los logs de acceso reales (no tengo el servidor). No ejecuté nada contra Oracle ni contra el SP `pr_vrfc_prms_susr`; no leí su cuerpo (vive en la BD, no en el repo).

## 2. Lo que queda sin desarrollar (depende del §1)

Se difiere, a propósito, hasta que haya identidad confiable:
2. Anotación `@RequierePermiso` + filtro, caché por sesión, procesos internos (timers 02:00, cargas — esos no pasan por REST y no se ven afectados por un filtro REST, pero **sí** por cualquier validación puesta en los `*ServiceImpl`).
3. Riesgos (endpoints compartidos, lecturas por POST como `selectByCriteria`, `/rprt/generar`).
4. Estimación completa.

## 3. Lo único que se puede adelantar sin decidir: el mapa de riesgos ya visible

- `selectByCriteria` y `/rprt/generar` son lecturas por POST: un filtro basado en el verbo HTTP las trataría como «registro». Cuando llegue el momento, el permiso se declara **por método**, no por verbo.
- Un endpoint compartido por varias pantallas tendrá un solo permiso exigido; si dos pantallas tienen permisos distintos, gana el más bajo (consulta) o hay que dividir el endpoint. El inventario del FE (botón → endpoint) es el insumo.

## 4. Prerrequisito mínimo propuesto (decisión del usuario)

Sin esto no hay plan. Opciones, de menor a mayor esfuerzo:

| Opción | Qué es | Pros | Contras |
|---|---|---|---|
| **A. Token firmado emitido en el login** (recomendada) | `validaUsuario` pasa a `POST` (clave en el body, no en la URL) y devuelve además un token firmado (HMAC/JWT corto: `idUsuario`, `idEmpresa`, expiración). El FE lo manda en `Authorization: Bearer` desde un nuevo interceptor. Un `ContainerRequestFilter` (`AUTHENTICATION`) lo valida, deja usuario y empresa en el `SecurityContext`, y rechaza 401 lo demás. Lista blanca: login, `/movil` (ya tiene su clave), healthchecks. | Identidad confiable; compatible con el FE actual (solo suma un header); la clave sale de la URL. | Toca login, un interceptor FE y todas las llamadas externas al API (móvil, integraciones, scripts) que hoy llegan sin credenciales: hay que inventariarlas. |
| **B. Sesión HTTP de WildFly (JSESSIONID)** | Login crea `HttpSession` en servidor; el filtro la lee. | Menos código FE. | CORS `*` con credenciales no funciona (hay que fijar origen); estado en servidor, peor para cluster. |
| **C. Solo mejorar lo actual** | Mantener identidad por body y validar en servidor, como RRHH #20. | Nada de login nuevo. | **No es seguridad**: lo falsifica quien llame directo. Solo cubre errores del FE. |

**Estimación solo del prerrequisito (opción A):** 3–4 días de BE (emisión/validación del token, filtro con lista blanca, `verificaPermiso` ligado al usuario del token en vez del de la URL, clave fuera de la URL) + ~1 día de FE (interceptor, manejo de 401) + 1–2 días de inventario y prueba de los clientes que hoy llaman sin credenciales. Desde ahí, el plan completo (§2) se estima aparte.

## 5. Decisiones que le tocan al usuario

1. ¿Se acepta que **la seguridad por acción en el BE exige primero autenticar cada request** (opción A o B)? Sin eso, la opción C es lo único disponible y no frena a un cliente que miente.
2. ¿Hay clientes externos (móvil, integraciones, scripts, Petro) que llamen `/rest` sin login? Cada uno necesitará credencial o excepción.
3. Si se hace el token: ¿la clave en la URL del login se corrige en el mismo cambio? (Recomendado; hoy queda en los logs.)

Nada de esto se implementó: no se cambió código ni se tocó SQL.
