# L-8 — Provisión y 1.4.02 al centavo, o bloqueo

Equipo omen-saa-1 · 2026-11-28 · lote 34, versión de producción del lunes 30-nov (auditoría §3.1 L-8, filas C08 y C09). Base: `ear/siguiente`.

## 1. El bloqueo de `/prdo/cerrar` (revisado antes de encenderlo)
**Defecto del lote 22.** `CierrePeriodoContableServiceImpl.cerrar` rechazaba con `CIERRE_PROVISION_DESCUADRADA` según `ControlProvisionInteresService.controlParaCierreContable`, que devolvía `calcular(...).cuadra`. Ese `cuadra` es el Y de **cuatro cosas**: libro de devengo contra libro de provisión por tipo (MVIC), saldo contable de cada cuenta **contra el libro MVIC**, grupos de cuentas y total contable. Las dos primeras comparan contra el libro de la corrida: el asiento manual D206 que el contador hace después del cierre de cartera **no está en el libro**, así que dejaba la contabilidad en 0 y la corrida seguía diciendo «descuadrado»; el bloqueo nunca se levantaba (salvo ajuste de último recurso registrado).
**Cambio.** `controlParaCierreContable` ahora mira solo la **contabilidad de hoy**, con todos los asientos vigentes del mes: la regla del contador, 1.4.02 contra 1.4.99.05 **por grupo de cuentas** (tipos que comparten alguna cuenta) y **en total**, tolerancia 0,005 (el cálculo por cuenta del lote 24, que `calcular` ya hace; se reutiliza, no se duplica). Rechaza solo si sigue ≠ 0. El mensaje dice las cuentas de cada grupo, los saldos, la diferencia y **el asiento que falta**: diferencia positiva (1.4.02 > 1.4.99.05) → «falta un asiento de provisión (D gasto de provisión / H 1.4.99.05) o bajar la 1.4.02»; negativa → «falta un asiento de devengo (D 1.4.02 / H ingreso de interés) o reducir la 1.4.99.05 (ajuste D-206)». Ya no depende de `isAjusteRegistrado`.
**Sigue igual**: solo rige con `saa.cartera.bloqueoCierreProvision=true` (apagada) y con el devengo completo activo al corte. **Responde a tu pregunta**: el semáforo (`/prdo/controlCierre`) no hacía este cálculo contable por sí solo (el C52 mide saldo contrario por cuenta, no 1.4.02 = 1.4.99.05); el cálculo reutilizado es el de `controlParaCierreContable`/`calcular` del lote 22/24.

## 2. `B17_1399_VS_G48` en el candado
Confirmado en el código: `ControlCierreServiceImpl` lo arma con `compara(...)`, que lo deja en **ERROR** si la diferencia es ≥ la tolerancia y en OK si no; solo sale **ADVERTENCIA** cuando no se puede medir (sin plantilla 37 o sin raíz de cartera) o no hay G48. El candado C51 toma todo control en ERROR (excusable con motivo). **Control nuevo `B17_1399_VS_G48_TIPO`** (`ControlProvisionCarteraService`): cada cuenta de provisión de la plantilla 37 (aux1 83, tipos 1 a 3) contra la `CG48PRCN` de la G48 de su tipo, ERROR si difiere en más de 0,005. El tipo de cada línea de la G48 (`CG48TPCR`: Q, P, H) se asocia al tipo de préstamo por la **última letra del código SB** del tipo (`PQ` → Q, `PH` → H, `PP` → P); cuentas compartidas se suman. Corre en transacción propia.

## 3. ⑧ redondeado por operación (`saa.cartera.provisionRedondeadaPorOperacion`, apagada por defecto)
Con la propiedad encendida, el ⑧ (`armaProvisionCartera`) suma, por cuenta de provisión, la provisión de **cada operación redondeada a 2 decimales** (`RedondeoProvision.aCentavos`: `BigDecimal.valueOf(v).setScale(2, HALF_UP)`, la misma función que `CarteraAlCorteServiceImpl.redondear`) en vez de redondear el total. Así 1.3.99.xx = la suma de las provisiones de la G48 al centavo y un re-cierre no abre diferencia (los RPV de centavos del re-proceso dejan de hacer falta). Sin la propiedad, el ⑧ es idéntico a hoy. `CarteraAlCorteServiceImpl` no se tocó (sigue sin redondear por operación a propósito: la G48 de mayo lo guarda sin redondear en código).
### ¿La G48 y el ⑧ usan el mismo redondeo? — lo que SÍ pude verificar y lo que no
- La G48 **no redondea en el código**: `GeneracionG48ServiceImpl` guarda `provisionRequeridaOriginal` y `provisionConstituida` como `Double` (líneas ~472-474). Si queda a 2 decimales es porque **la columna lo hace** (`CG48PRRO/CG48PRCN`, de 2 decimales según el modelo del reporte, hermano de `CCPMPRRO NUMBER(20,2)`); **no hay DDL de `RPR.CG48` en el repo** para confirmarlo. Si es `NUMBER(…,2)`, Oracle redondea mitad hacia arriba; `HALF_UP` sobre la representación decimal del `double` es la misma regla salvo empates binarios (p. ej. 2,675), que en Oracle dependen de cómo el driver convierte el `double`.
- La `CG48PRCN` de un mes es la `CG48PRRO` **del mes anterior** (`mapaProvisionAnterior`, limitada a `valorSujetoProvision`), y el ⑧ del cierre del mes V−1 usa `vsap × porcentaje` de `CarteraAlCorteServiceImpl`; el cálculo de la G48 (`valorSujetoProvision × porcentaje`) y el del ⑧ son **dos rutas** que el doc del cierre dice equivalentes (D-015) pero que este lote no unifica.
- Por eso **no es una afirmación de «misma función»**: queda como hipótesis que el control `B17_1399_VS_G48_TIPO` y la aceptación (abajo) comprueban con datos. Si en la copia aparecen centavos de diferencia con la propiedad encendida, la causa está en esa conversión o en las dos rutas, no en el ⑧.

## 4. Propiedades para el PASE
| Propiedad | Valor | Cuándo |
|---|---|---|
| `saa.cartera.bloqueoCierreProvision` | `true` | con el cambio del bloqueo ya desplegado (sin esto, el rechazo seguía dependiendo del libro) |
| `saa.cartera.provisionRedondeadaPorOperacion` | `true` | **después** de la regresión del ⑧ en la copia (cambia el asiento del ⑧) |
Dependen de que el devengo completo esté activo al corte (`saa.cartera.devengoCompletoDesde`) para el primero.

## 5. Aceptación del cuadre (NO corre aquí)
1. **Bloqueo**: mes con D206 registrado después del cierre de cartera, 1.4.02 = 1.4.99.05 en la contabilidad → `/prdo/cerrar` cierra aunque la corrida diga «descuadrado». Sin el D206 → rechaza nombrando las cuentas, la diferencia y el asiento que falta.
2. **⑧ redondeado**: julio v9 **sin los RPV**, con la propiedad encendida y un cierre de cartera: 1.3.99.15 = 2.785.811,38 y 1.3.99.05 = 584.387,31 (= G48 867); un re-cierre no abre diferencia; `B17_1399_VS_G48` y `B17_1399_VS_G48_TIPO` en OK.
3. Con la propiedad apagada: el ⑧ idéntico al de hoy.

## 6. Archivos
Nuevos: `crd/service/RedondeoProvision.java`, `ControlProvisionCarteraService.java`, `crd/serviceImpl/ControlProvisionCarteraServiceImpl.java`, este doc, `src/test/java/com/saa/ejb/crd/service/RedondeoProvisionPruebas.java`, `tools/pruebas/correr-pruebas-l8.sh`. Modificados: `ControlProvisionInteresServiceImpl` (`controlParaCierreContable` contable), `CierrePeriodoContableServiceImpl` (condición y mensaje), `CierreCarteraServiceImpl` (⑧ con `RedondeoProvision`), `ControlCierreServiceImpl` (un `@EJB` y el control por tipo tras `B17_1399_VS_G48`). Sin DDL.

## 7. No verificado
Nada corrió contra base ni WildFly. Faltan: la escala de `CG48PRCN` (DDL de `RPR.CG48`); que `CG48TPCR` traiga Q/P/H para todos los productos (se toma la inicial del nombre del producto, con «E» → «Q»; un producto con otra inicial no se asignaría a ningún tipo); que los tipos 1 a 3 de la plantilla 37 correspondan a PQ/PH/PP en el orden esperado (se resuelve por el código SB del tipo); y los números de la aceptación.
