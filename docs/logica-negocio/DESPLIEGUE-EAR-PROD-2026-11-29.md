# EAR «prod-1129»: versión de producción del lunes 30-nov-2026

**omen-saa-1-arb, 2026-11-28.** Pedido L-1 de `MENSAJE-EQUIPO-DESARROLLO-PRODUCCION-29112026` (D-255). Lleva los pedidos
L-2 a L-12 de los equipos 1, 2 y 3, más N-1 y N-3. El equipo 2 programó L-3 a L-6; omen1 programó lo demás e integró.

**Primero va a la regresión del líder en la copia del re-proceso.** Solo lo que pase va a producción.

## 1. El EAR
- `F:\ears\asoprep\prod-1129\SaaEAR.ear`, SHA-256 `6F032DDFBDB6C9A108832D417A0E26C8B4666B7FF67D942E9DA0DBED61AB9F1B`.
  - 3 partes en `partes\`. Se unen con `copy /b SaaEAR.ear.part00+SaaEAR.ear.part01+SaaEAR.ear.part02 SaaEAR.ear`.
  - `unzip -t` sin errores.
- `saaBE.war` `10E7F5A736E6EB73F9878483C38EE1E11A52893AB25A0A6D70E9F9632D8F21B0`.
  - Es la rama **`ear/prod-1129`** = `a5085135`, con `mvn -o clean package`.
  - Las 16 baterías de pruebas sin framework salen en verde: C33, C46, C48, C50–C53, L4–L10, N1 y N3.
- `SaaFE.war` `FC0CDAE0CE50806042BD79D1B44C5FE3D9CD9B9D2C76AB78C837803E4781F240`.
  - Es saaFE `main` `dc73731`, compilado con `ng build --configuration production`.
  - Lleva el mismo `WEB-INF/web.xml` del EAR anterior.
- **Vuelta atrás:** `F:\ears\asoprep\prod-1127\SaaEAR.ear` (`C97C3671…6FA151`). Los scripts 01–03 solo agregan columnas
  y plantillas, así que el EAR anterior funciona con ellos.
- **No lleva** C19b, los lotes VCN ni `5b024151`. La N-4 (`abc41469`) quedó en `ear/siguiente` para el EAR siguiente.

## 2. Qué trae, encima de prod-1127

| Pedido | Qué | Propiedad (apagada) |
|---|---|---|
| C48 (4.1) | cuotas 7 con fecha de la operación; control de cuotas 7 sin fecha | `saa.cartera.bloqueoCuotas7SinFecha` |
| C50 (1.2) | G atadas a la corrida; G_DESACTUALIZADAS; regenera sola | — |
| C51 (1.1) | candado de `/prdo/cerrar`, con excepciones con motivo en CNT.HCPR; `GET /prdo/candado` | `saa.cierres.candadoCierre` |
| C52 (2.5) | saldo contrario por cuenta; regularización de redondeos | — |
| C53 (4.2) | aportes sin asiento; 2.1 contra módulo | `saa.cartera.bloqueoAportesSinAsiento` |
| L-2 (FE) | sin «Cerrar con diferencias»; excepción con motivo por control | — |
| L-3 (eq. 2) | validación de las G: estado 4 «con errores de validación»; reglas nuevas; FE descarga `_PRELIMINAR` | — |
| L-4 (eq. 2) | datos obligatorios del partícipe y cédula (dígito y única) en `/entd`, `/prtc` y `/extr`, y en los tres formularios | — |
| L-5 (eq. 2) | la G41 y la G45 leen la ficha; género; D-152 | — |
| L-6 (eq. 2) | datos faltantes: la ejecución queda en 4 con la lista; `GET /ejrc/faltantes/{codigo}` | — |
| L-7 | integridad del B17 (`B17_OFICIAL`) en ERROR | — |
| L-8 | bloqueo por provisión con la contabilidad del día; `B17_1399_VS_G48_TIPO`; ⑧ redondeado | `saa.cartera.bloqueoCierreProvision`, `saa.cartera.provisionRedondeadaPorOperacion` |
| L-9 | cobro «9»/«09» duplicado por préstamo, valor y fecha de afectación; omisión con motivo (BE y FE) | — |
| L-10 | carga Petro con alerta: motivo para aplicar o confirmar (BE y FE) | — |
| L-12 | la mayorización regulariza los redondeos antes de mayorizar (BE y FE manda el usuario) | — |
| N-1 | B17 de diciembre (3403 = 5 − 4); cierre del ejercicio y traslado del resultado el 1-ene | — |
| N-3 | la re-imputación asienta su reclasificación por componente | — |

## 3. Scripts: carpeta `F:\ears\asoprep\prod-1129\scripts\` (orden y COMMIT en `LEEME.txt`)

- **Antes del EAR:**
  - `rpr/413` (obligatorio);
  - `cnt/415` (plantilla 40);
  - `cnt/416` (plantilla 41);
  - bloques 0 a 2 del `e2-113`, solo lectura, para saber cuántas cédulas duplicadas hay.
- **Después:**
  - `e2-114`, solo lectura;
  - `412`, solo con el visto bueno del cuadre;
  - controles L-11, solo lectura.

## 4. Lo que hay que saber antes de encender
1. **B17 de agosto a octubre 2026:** la L-7 marca 3404 = −406.937,35 en los B17 del cuadre de esos meses. Está en consulta
   con el cuadre. Con el candado encendido, esos meses no cierran.
2. **Ficha incompleta (L-4):** no se puede editar sin completarla. Las cédulas duplicadas no se pueden editar hasta
   depurarlas (`e2-113`).
3. **Defecto de producción hoy, que corrige el FE de la L-4:** editar la entidad y la ficha del partícipe borraba el
   estado civil, el rol, el sexo y las cargas familiares. Los datos ya borrados no vuelven solos: el equipo 2 prepara la
   medición contra `EXTR`.
4. **L-3 y L-6 en la regresión:** mayo, junio o julio pueden quedar en estado 4 por una regla nueva o por un jubilado
   o cesante sin fecha. Es lo esperado: completar el dato y regenerar.
5. **L-12:** sin la plantilla 40, mayoriza igual y avisa.
6. **L-8:** `provisionRedondeadaPorOperacion` se enciende solo si julio sin RPV da 1.3.99.15 = 2.785.811,38 y
   1.3.99.05 = 584.387,31. No hay prueba de que la G48 redondee igual que el ⑧.
7. **N-3:** el reparto de la mora a ingreso es propuesta de omen1 y lo confirma el contador. La reclasificación de mayo
   solo se pudo contrastar en el capital.
8. **N-1:** el cierre del ejercicio se corre en enero 2027 con enero abierto: primero simular y después grabar.

## 5. Después de desplegar
- Revisar el log del arranque: sin `ERROR` ni `ORA-`.
- Humo de solo lectura:
  - abrir el cierre de período y ver que `GET /prdo/candado` responda;
  - abrir una carga Petro;
  - ver que el Resumen Financiero y las G de una ejecución existente se lean.
- Encender las propiedades del §2 solo después de la regresión, una por una.
