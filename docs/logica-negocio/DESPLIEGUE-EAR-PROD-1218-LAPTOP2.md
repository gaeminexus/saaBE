# Despliegue EAR prod-1218 — estado de cuenta con el detalle de pagos (laptop2, 2026-12-18)

**Lo despliega el líder.** El equipo `lap-saa-2` no despliega.

# prod-1229b (2026-12-29, reemplaza a prod-1229 y a prod-1228)

- **Archivo:** `C:\ears\Asoprep\prod-1229b\SaaEAR.ear`, SHA-256
  `1693B60C6F14170C47FE91E5B85FD72721712A76E7EBB6BB52F8C741E2281EDE`, 64.142.547 bytes.
- **Backend:** el mismo `saaBE.war` de prod-1229 (prod-1228 más `b038ff42`), comprobado byte a byte.
  **Frontend:** saaFE `4c10179e`, con `ng build` de producción. Desde `f7a4a828` (prod-1228) solo cambió esta
  corrección y documentos. La estructura del `SaaFE.war` es igual a la de prod-1229, salvo los hashes de los
  `.js`, y `index.html` está en la raíz.
- **Es prod-1229 más:** la base de renta de la retención emitida ya no duplica la base 0 %
  (`cxc/RETENCION-BASE-RENTA-DUPLICA-BASE-CERO.md`).
- **Scripts y propiedades:** ninguno.
- **Después de desplegar:**
  1. abrir `/Saa/`;
  2. lo mismo que prod-1229: volver a subir el XML de la NC 001-004-000082614 y revisar su asiento;
  3. emitir la retención de la nota de venta 001-001-000006767: la base de renta debe salir 9,90 y no 19,80.
- **Vuelta atrás:** prod-1228.

- **Archivo:** `C:\ears\Asoprep\prod-1229\SaaEAR.ear`, SHA-256
  `2B94E615F7CE71A9EAA20FD1E7F46CE647C2EAEDF4E03B39A938436EC2C0B503`, 64.142.379 bytes.
- **Base: prod-1228 de lap-saa-1**, que ya está desplegado: saaBE `34c3dc57` y el `SaaFE.war` de prod-1223d, que
  quedó **idéntico byte a byte**. Sobre esa base se aplicó solo el commit `b038ff42` (cherry-pick sin commit, en un
  worktree temporal).
- **No lleva el D-325 de lap-saa-1** (`8e3f764b` y `83cb4a4e`, mora por tramos), que ya está en `main`. Ese cambio
  necesita su script lap1-20 antes del EAR, y lo publica su equipo.
- **Es prod-1228 más:** la NC de compra con un cargo que no se devuelve (`cxp/NC-COMPRA-CARGOS-NO-DEVUELTOS.md`). El
  cargo, por ejemplo el derecho de emisión de una póliza cancelada, se toma como cobro y no como reverso de gasto.
  Además, el mensaje de diferencia de la NC ya no cruza los valores.
- **Verificado:** `mvn package`; pruebas 16/0 (`cargosncompra`); `ReglaCargosNotaCreditoCompra.class` está dentro del
  EAR; la lista de archivos del EAR es igual a la de prod-1228.
- **Scripts y propiedades:** ninguno.
- **Después de desplegar:**
  1. abrir `/Saa/`, que debe cargar el inicio de sesión;
  2. la NC 001-004-000082614 quedó en estado ERROR, así que **no se reintenta con «Registrar»: hay que volver a
     subir su XML**;
  3. revisar el asiento: DEBE proveedor 6.853,00; HABER gasto 5.959,13 (o 5.959,58 más un DEBE de 0,45 si el
     derecho de emisión es de otra cuenta); HABER IVA 893,87.
- **Vuelta atrás:** prod-1228.

# prod-1223d (2026-12-23, reemplaza a prod-1223c)

- **Archivo:** `C:\ears\Asoprep\prod-1223d\SaaEAR.ear`, SHA-256
  `379588C8BB27F560CA0339A2B2BED6917952F66C7595007EB389BA41720C952C`, 64.139.361 bytes.
- **Backend:** saaBE `c49dcd0b`. **Frontend:** saaFE `f7a4a828`, con `ng build` de producción. La estructura del
  `SaaFE.war` es igual a la de prod-1223.
- **Es prod-1223c más:**
  - **vacaciones gozadas pagadas al sueldo**, con la propiedad nueva `saa.rhh.vacacionesGozadasAlSueldo`
    (`rhh/VACACIONES-GOZADAS-AL-SUELDO.md`). Encendida, sueldo más vacaciones da exacto el sueldo mensual;
  - el aviso de «novedades sin aprobar» del periodo ya no cuenta las anuladas.
- **Verificado:** `mvn -q compile`; pruebas 15/0 (`vacacionesgozadas`), 9/0 y 17/0; `ng build` sin errores. Las
  clases nuevas están dentro del EAR.
- **Antes de desplegar: encender la propiedad** en el WildFly de producción. Sin ella, todo sigue como en
  prod-1223c. Con jboss-cli:
  `/system-property=saa.rhh.vacacionesGozadasAlSueldo:add(value=true)`
  O en `standalone.xml`, dentro de `<system-properties>`:
  `<property name="saa.rhh.vacacionesGozadasAlSueldo" value="true"/>`.
- **Scripts:** ninguno.
- **Después de desplegar:**
  1. abrir `/Saa/`, que debe cargar el inicio de sesión;
  2. rehacer **solo** las dos solicitudes de diciembre que no cerraban al sueldo: anular la aprobación, crear una
     nueva con las mismas fechas, aprobar y recalcular. La novedad debe ser sueldo × días / 30, y sueldo más
     vacaciones debe dar el sueldo mensual exacto.
- **Vuelta atrás:** prod-1223c. Si solo se quiere volver a 1/24, basta poner la propiedad en `false`.

# prod-1223c (2026-12-23, reemplaza a prod-1223; prod-1223b NO SE USA)

- **Archivo:** `C:\ears\Asoprep\prod-1223c\SaaEAR.ear`, SHA-256
  `75C52726F23F91E31515F751E0F49731B745AD9FAAA4301D788F2D4C9AE26422`, 64.138.096 bytes.
- **Backend:** saaBE `d22b0e36` (el código es el de `860a34e9`; después solo cambiaron documentos).
  **Frontend:** saaFE `f96342fc`, con `ng build` de producción.
- **Es lo de prod-1223b más:** Novedades no ofrece para aprobar las novedades anuladas. Las muestra como «No ·
  anulada», sin editar ni borrar.
- **Por qué prod-1223b no sirve:** su `SaaFE.war` llevaba el sitio dentro de una carpeta `browser/` en vez de en la
  raíz, y `/Saa/` respondía **Forbidden**. Se desplegó, falló, y el usuario volvió a prod-1223. En prod-1223c se
  comparó la lista de archivos del `SaaFE.war` con la de prod-1223: es idéntica salvo el hash de `main-*.js`.
- **Comprobado dentro del EAR:**
  - en el FE, los textos «Anular aprobación» y «Novedad anulada: no entra en el rol»;
  - en el BE, `ReglaAnularSinNovedad` y `ReglaValorDiaVacaciones`.
- **Scripts:** ninguno.
- **Después de desplegar:**
  1. abrir `/Saa/`, que debe cargar el inicio de sesión;
  2. terminar la #82: anular la aprobación, crear la solicitud nueva, aprobarla y recalcular diciembre.
- **Vuelta atrás:** prod-1223.

# prod-1223b (2026-12-23) — DEFECTUOSO, NO USAR: `/Saa/` da Forbidden

- **Archivo:** `C:\ears\Asoprep\prod-1223b\SaaEAR.ear`, SHA-256
  `6DEE26B6CE264D916EBECA47BB82C262526263E54CD8D3875BF471243DDDAD60`, 64.137.839 bytes.
- **Backend:** saaBE `860a34e9`. **Frontend:** saaFE `e521f1d`, con `ng build` de producción. Se arma igual que
  prod-1218.
- **Es prod-1223 más:**
  - **anular la aprobación de una solicitud de vacaciones cuya novedad ya se borró.** Devuelve los días y deja la
    solicitud ANULADA, si el periodo no está pagado. Caso: la solicitud #82;
  - **la pantalla de Vacaciones** (`rhh/PANTALLA-VACACIONES-FILTROS-Y-AYUDAS.md`): colaborador por cédula o nombre,
    estado «Todos», filtro por mes o periodo, textos en los botones y acciones según el estado;
  - **en Novedades de nómina,** una línea creada por una solicitud de vacaciones no se puede borrar.
- **Verificado:** `mvn -q compile`; pruebas 9/0 (`anularsinnovedad`) y 17/0 (`valordiavacaciones`); `ng build` sin
  errores. Dentro del EAR están las clases nuevas y el texto «Anular aprobación».
- **Scripts:** ninguno.
- **Después de desplegar:** anular la aprobación de la #82, crear una solicitud nueva con las mismas fechas,
  aprobarla y recalcular diciembre de ese colaborador.
- **Vuelta atrás:** prod-1223.
- **No verificado:** nada se probó en el navegador ni contra Oracle.

# prod-1223 (2026-12-23, reemplaza a prod-1221b)

- **Archivo:** `C:\ears\Asoprep\prod-1223\SaaEAR.ear`, SHA-256
  `ADEB7B6DDE0F170B2F059712A33A4DDBA3582C2324EB374EB3F5C32610B3156C`, 64.137.387 bytes.
- **Backend:** saaBE `eb2f7ddd` (origin/main), worktree limpio, `mvn clean package -DskipTests`.
- **Frontend:** el mismo `SaaFE.war` de prod-1221b (saaFE `526c456`), comparado byte a byte. saaFE no cambió.
- **Es prod-1221b más el valor del día de vacaciones** (`rhh/VALOR-DIA-VACACIONES-MESES-SIN-BASE.md`):
  - la base sale de los renglones de la nómina, y solo cuentan los meses con base y días;
  - solo se ponderan los saldos de apertura.
- **Verificado:** `mvn -q compile` y las pruebas `correr-pruebas-valordiavacaciones.sh`, 17/0. Las clases nuevas
  están dentro del EAR.
- **Scripts:** ninguno nuevo.
- **Después de desplegar, en este orden:**
  1. **Prueba de solo lectura:** `GET /SaaBE/rest/sldv/valorDia/{idEmpleado}/2026-12-01` del colaborador de la
     solicitud #81 → unos 66,67, antes 39,10. Si da error, la JPQL nueva falla: volver a prod-1221b.
  2. **Volver a correr la acreditación de vacaciones** de 2026 (pantalla «Acreditar vacaciones» o
     `POST /rest/sldv/acreditar`), con un corte **igual o posterior** al de la última corrida. Con un corte anterior,
     los días asignados bajan.
  3. **Solicitudes de diciembre #81, #82, #83 y #84:**
     - en Gestión → Vacaciones, filtrar por estado «Aprobada» y, en cada una, pulsar el botón «Cancelar» (ícono
       `block`) con un motivo. Eso llama a `anularAprobacion`: la novedad queda anulada, los días vuelven al saldo
       y la solicitud pasa a ANULADA, **que ya no se puede volver a aprobar**;
     - crear una **solicitud nueva** con las mismas fechas y aprobarla;
     - recalcular diciembre.
- **Vuelta atrás:** prod-1221b.
- **No verificado:** las dos consultas JPQL nuevas contra Oracle y WildFly.

# prod-1221b (2026-12-21, reemplaza a prod-1221)

- **Archivo:** `C:\ears\Asoprep\prod-1221b\SaaEAR.ear`, SHA-256
  `8AA9D0F2F4FDE560394DB178A6BD0101CB59D5699EE4DC04F3930C7EE469AE0A`, 64.136.500 bytes.
- **Backend:** saaBE `76052839` (origin/main), worktree limpio, `mvn clean package -DskipTests`.
- **Frontend:** saaFE `526c456` (origin/main), `ng build` de producción. Se arma igual que prod-1218.
- **Es prod-1221 más el firmado con la solicitud en comité** (`crd/API-FIRMADO-CON-SOLICITUD-EN-COMITE.md`):
  - con la solicitud en aprobación se puede subir el firmado exigido (formulario de licitud de fondos) desde la
    tarjeta «Documentos que se firman»;
  - los demás adjuntos, cambios y borrados siguen cerrados;
  - antes, el comité no podía aprobar una solicitud de USD 10.000 o más que llegara sin el firmado.
- **Verificado:** `mvn -q compile`; pruebas `correr-pruebas-firmadoencomite.sh` 30/0 y
  `correr-pruebas-documentoimpreso.sh` 37/0 (las de omen-saa-1 siguen pasando); `ng build` sin errores. Dentro del
  EAR están las clases nuevas y el texto nuevo del FE.
- **Scripts:** ninguno nuevo. Si los de prod-1217c no se corrieron, van antes, como en prod-1218.
- **Prueba de humo:** la de prod-1221, y además:
  - en una solicitud de USD 10.000 o más que esté en comité, subir el firmado desde la tarjeta → «Firmado cargado»;
    después, el comité aprueba sin `LICITUD_SIN_FIRMA`;
  - en esa misma solicitud, la sección Adjuntos sigue rechazando otro tipo.
- **Vuelta atrás:** prod-1221, o lo que corresponda de prod-1218b y prod-1218 si esos no se desplegaron.
- **No verificado:** el flujo contra Oracle y WildFly.

# prod-1221 (2026-12-21, reemplaza a prod-1218b)

- **Archivo:** `C:\ears\Asoprep\prod-1221\SaaEAR.ear`, SHA-256
  `177FBD1659412EB4AE713C1C7675D55E051255AC62D751273F24853B4061094C`, 64.134.681 bytes.
- **Backend:** saaBE `3bdc0188` (origin/main), worktree limpio, `mvn clean package -DskipTests`.
- **Frontend:** el mismo `SaaFE.war` de prod-1218b (saaFE `334876d`). saaFE no cambió.
- **Es prod-1218b más el arreglo del ATS** (`sri/ATS-CLIENTE-EXTERIOR-DENOCLI-IDCLIENTE.md`):
  - el nombre de un cliente con pasaporte o del exterior (`denoCli`) sale sin tildes, ñ ni signos;
  - la pantalla del ATS avisa cuando una identificación de cliente o proveedor no tiene de 3 a 13 letras o dígitos.
    El valor se declara igual, así que el DIMM lo sigue rechazando hasta que se corrija el titular.
- **Scripts:** ninguno nuevo. Si los de prod-1217c no se corrieron, van antes, como en prod-1218.
- **Prueba de humo:** la de prod-1218b, y además generar el ATS del periodo del cliente del exterior sin enviarlo:
  - sale el aviso del nombre ajustado;
  - sale el aviso de la identificación de 15 dígitos, una sola vez;
  - el XML lleva `denoCli` sin el punto.
- **Vuelta atrás:** prod-1218b; si no se desplegó, la de prod-1218.

# prod-1218b (2026-12-18, reemplaza a prod-1218, que no se desplegó)

- **Archivo:** `C:\ears\Asoprep\prod-1218b\SaaEAR.ear`, SHA-256
  `D8A939FD31B1525D1A1866D63279530A2BCEDFF99B3F0DA0261B0BD08F2E9BF5`, 64.131.507 bytes.
- **Backend:** saaBE `e0bd100b` (origin/main), worktree limpio, `mvn clean package -DskipTests`.
- **Frontend:** saaFE `334876d` (origin/main), `ng build` de producción.
- **Se arma igual que prod-1218** (más abajo): el mismo `application.xml`, los mismos `assets` y el mismo
  `META-INF`/`web.xml` del FE.
- **Es prod-1218 más dos cambios de `lap-saa-1`:**
  - **rhh** (`b7e61b4c`): los reportes de nómina ya no imprimen las nóminas EXCLUIDA (6) ni ANULADA (5). Son el rol
    consolidado y el detallado, el resumen de aportes, el control IESS y el F107. Solo cambian 5 plantillas
    (`.jrxml` + `.jasper`).
  - **cxp** (`334876d`, FE): Gestión de Documentos ofrece «Subir XML» también en ERROR (4), cuando el documento no
    llegó a registrarse.
- **Comprobado al abrir el EAR:**
  - los 5 `.jasper` de rhh son idénticos a los del repo;
  - el `.jasper` de cxp del estado de cuenta sigue igual (50.317 bytes);
  - el FE trae «Con detalle de pagos» y el nuevo aviso de «Subir XML».
- **Scripts:** ninguno nuevo. `rhh/sql/lap1-18` es un diagnóstico de solo lectura y no hace falta correrlo para
  desplegar. Si los scripts de prod-1217c no se corrieron, van antes, como en prod-1218.
- **Prueba de humo:** la de prod-1218, y además:
  - el rol consolidado de noviembre de 2026 ya no muestra a los excluidos (eran 8 de 29);
  - Gestión de Documentos abre, y un documento en ERROR sin registro muestra el botón «Subir XML».
- **Vuelta atrás:** la misma que la de prod-1218.
- **No verificado:** lo mismo que en prod-1218. El cambio de lap-saa-1 lo verificó su propio equipo; aquí solo se
  comprobó que está dentro del EAR.

# prod-1218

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
