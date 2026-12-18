# Despliegue EAR prod-1218 — estado de cuenta con el detalle de pagos (laptop2, 2026-12-18)

**Lo despliega el líder.** El equipo `lap-saa-2` no despliega.

## El EAR

- **Archivo:** `C:\ears\Asoprep\prod-1218\SaaEAR.ear`, en la laptop GN-LIDE01.
- **SHA-256:** `AA4BF1CEEDD06E951B5A28F87C8962574B406BA2784079DDA5BD7E32AB9E5D9A`, 64.130.067 bytes.
- **Backend:** saaBE `29e92ec3` (origin/main), armado en un worktree limpio con
  `mvn clean package -DskipTests` → `saaBE.war`.
- **Frontend:** saaFE `6c5b785` (origin/main), con `ng build` de producción. `SaaFE.war` lleva:
  - el contenido de `dist/saaFE/browser/` y `3rdpartylicenses.txt`;
  - el `META-INF` y el `WEB-INF/web.xml` del `SaaFE.war` de `C:\ears\Asoprep\produccion`.
- **Resto del EAR:** `META-INF/application.xml` (contextos `Saa` y `SaaBE`) y `assets/img` copiados del EAR de
  `C:\ears\Asoprep\produccion`.
- **El WAR del borde** (`SaaMovilBE.war`, en el .3) **no cambia**.

## Qué trae

Es **prod-1217c más el estado de cuenta con el detalle de pagos**. Desde `9d3010bf`/`a9d25ef4` (prod-1217c), `main`
solo recibió este frente en `src`; lo demás son documentos y SQL. Por eso este EAR **reemplaza a prod-1217c**,
que no se había desplegado.

Lo de prod-1217c (licitud de fondos, PEP, egresos, nacionalidad, ATS de NC/ND, reestructuración en estado 8) está
registrado en `DESPLIEGUE-EAR-PROD-2026-12-08.md` §prod-1217, §1217b y §1217c.

**Lo nuevo:**
- **Estado de Cuenta de Titular:**
  - el grupo «Resumen» exporta en CSV y PDF, igual que antes;
  - el grupo «Con detalle de pagos» exporta en PDF y Excel desde `/aplc|aplp/reporteDocumentos`.
- **Reporte de documentos por tercero:**
  - con titular, no hay tope de un año y las fechas son opcionales;
  - el anticipo cruzado sale con su número y su fecha;
  - un pago directo sin forma sale como «Sin registrar»;
  - hay una sección de saldo a favor, que no suma al saldo;
  - hay una cabecera de titular;
  - el Excel trae la columna «Observación del pago».
- **El PDF de resumen** pone el nombre, la identificación y el saldo en renglones separados.

Diseño y contrato: `docs/logica-negocio/cxp/API-ESTADO-CUENTA-DETALLE-PAGOS.md`.

## Antes de desplegar

- **Scripts de este frente:** ninguno.
- **Scripts de prod-1217c:** si todavía no se corrieron, son los mismos y en el mismo orden: 486 (si falta) → 490 →
  491 → 492 → 459. prod-1218 trae las entidades que mapean sus columnas, **así que van antes del EAR**, igual que
  con prod-1217c.

## Despliegue y después

1. Verificar el hash en el servidor:
   `Get-FileHash <ruta>\SaaEAR.ear -Algorithm SHA256` → `AA4BF1CE…AB9E5D9A`.
2. Desplegar.
3. Prueba de humo de prod-1217c. Además, la de este frente, de solo lectura (§6 del diseño):
   - **Cliente con `COMPRADOR` = 83**, detalle en PDF y sin fechas:
     - salen las facturas de la 531 a la 669;
     - la 608, la 623 y la 637 salen pagadas el 15-dic-2025 por transferencia, y la 650 el 4-mar-2026;
     - el saldo es igual al de la pantalla.
   - **Cliente con `COMPRADOR` = 73**, con estado «Todos»: saldo 0,00 y un anticipo disponible de 6,98 en «Saldo a
     favor».
   - **Un proveedor con retención, transferencia y anticipo:** salen las tres líneas, con número.
   - **Otra pantalla que exporte a PDF**, por ejemplo Consulta de Contratos: sale igual que antes.

## Vuelta atrás

**prod-1217c**: `F:\ears\asoprep\prod-1217c\SaaEAR.ear`, en la OMEN. Si prod-1217c tampoco se había desplegado, la
vuelta atrás es el EAR que esté hoy en el servidor.

## No verificado

- Nada se probó en WildFly ni en un navegador.
- Las consultas JPQL nuevas (`left join a.anticipoOrigen`, la de anticipos disponibles) solo están compiladas. Si
  alguna falla, revienta la primera vez que se pide el detalle; el resto del sistema no la usa.
- El `application.xml`, los `assets` y el `web.xml` del FE son los del EAR de producción de octubre que está en esta
  laptop, no los de prod-1217c, que están en la OMEN. Los EAR de diciembre declaran que conservan los mismos, pero
  no se compararon byte a byte.
- **El Excel con «Observación del pago» es texto interno:** no se entrega al cliente sin revisarlo.
