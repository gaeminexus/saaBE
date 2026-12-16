package com.saa.ejb.cxc.serviceImpl;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamWriter;
import org.w3c.dom.NodeList;
import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.cxc.dao.RetencionV2DaoService;
import com.saa.ejb.cxc.dao.PathRetencionV2DaoService;
import com.saa.ejb.cxc.service.RetencionV2Service;
import com.saa.ejb.cxc.service.EmailFacturaService;
import com.saa.model.cxc.DetalleRetencionV2;
import com.saa.model.cxc.RetencionV2;
import com.saa.model.cxc.NombreEntidadesCobro;
import com.saa.model.cxc.PathRetencionV2;
import com.saa.rubros.Estado;
import com.saa.rubros.Rubros;
import com.saa.rubros.TipoAsientos;
import jakarta.ejb.EJB;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.annotation.Resource;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import jakarta.xml.soap.MessageFactory;
import jakarta.xml.soap.SOAPBody;
import jakarta.xml.soap.SOAPConnection;
import jakarta.xml.soap.SOAPConnectionFactory;
import jakarta.xml.soap.SOAPElement;
import jakarta.xml.soap.SOAPEnvelope;
import jakarta.xml.soap.SOAPMessage;
import jakarta.xml.soap.SOAPPart;
@Stateless
public class RetencionV2ServiceImpl implements RetencionV2Service {

	/** U-3: todo proceso que graba valida el usuario PRIMERO. */
	@jakarta.ejb.EJB
	private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;
	
	// Constantes para códigos del SRI
	// private static final String COD_IVA = "2";
	private static final String COD_POR_IVA_15 = "2";
	
	@EJB
	private com.saa.basico.ejb.DetalleRubroService detalleRubroService;

	@EJB
	private RetencionV2DaoService retencionV2DaoService;
	
	@EJB
	private PathRetencionV2DaoService pathRetencionV2DaoService;

	@EJB
	private com.saa.ejb.signature.service.SignatureService signatureService;

	@EJB
	private com.saa.ejb.cnt.service.AsientoContableService asientoContableService;

	@EJB
	private com.saa.ejb.cxp.service.AplicacionPagoCxpService aplicacionPagoCxpService;

	@EJB
	private com.saa.ejb.cxp.dao.AplicacionPagoCxpDaoService aplicacionPagoCxpDaoService;

	@EJB
	private EmailFacturaService emailFacturaService;

	@EJB
	private com.saa.ejb.reporte.service.ReporteService reporteService;

	/** Lote 12 (VCN #7): valida las lineas de renta contra la tarifa activa de TSRI. */
	@jakarta.ejb.EJB
	private com.saa.ejb.cxc.service.TarifaRetencionService tarifaRetencionService;

	@PersistenceContext
	private EntityManager em;

	/** C17: anulación del asiento con la regla de período cerrado (reverso en período abierto). */
	@jakarta.ejb.EJB
	private com.saa.ejb.cnt.service.AsientoService asientoService;

	@Resource
	private SessionContext sessionContext;
	@Override
	public RetencionV2 selectById(Long id) throws Throwable {
		return retencionV2DaoService.selectById(id, NombreEntidadesCobro.RETENCION_V2);
	}
	@Override
	public void remove(List<Long> id) throws Throwable {
		RetencionV2 entidad = new RetencionV2();
		for (Long registro : id) {
			com.saa.model.cxc.RetencionV2 existente = em.find(com.saa.model.cxc.RetencionV2.class, registro);
			if (existente != null) {
				com.saa.ejb.cxc.util.ComprobanteConNumero.exigirSinNumero(registro, existente.getNumero(), "la retención");
			}
			retencionV2DaoService.remove(entidad, registro);
		}
	}
	@Override
	public void save(List<RetencionV2> lista) throws Throwable {
		for (RetencionV2 registro : lista) {
			retencionV2DaoService.save(registro, registro.getId());
		}
	}
	@Override
	public List<RetencionV2> selectAll() throws Throwable {
		List<RetencionV2> result = retencionV2DaoService.selectAll(NombreEntidadesCobro.RETENCION_V2);
		if (result.isEmpty()) {
			throw new IncomeException("Busqueda total RetencionV2 no devolvio ningun registro");
		}
		return result;
	}
	@Override
	public RetencionV2 saveSingle(RetencionV2 entidad) throws Throwable {
		System.out.println("saveSingle - RetencionV2");
		if (entidad.getId() == null) {
			entidad.setEstado(Long.valueOf(Estado.ACTIVO));

			if (entidad.getPtoEmision() == null || entidad.getPtoEmision().getId() == null)
				throw new IncomeException("Debe especificar un punto de emisión para la retención V2");
			if (entidad.getFacturador() == null || entidad.getFacturador().getId() == null)
				throw new IncomeException("Debe especificar un facturador para la retención V2");

			String tipoComprobante = "07"; // Retención
			String tipoEmision = "1";

			try {
				com.saa.model.cxc.Facturador facturador = em.find(com.saa.model.cxc.Facturador.class, entidad.getFacturador().getId());
				if (facturador == null)
					throw new IncomeException("Facturador con ID " + entidad.getFacturador().getId() + " no encontrado");
				entidad.setFacturador(facturador);

				// Obtener ambiente desde el facturador (BD) — fuente autoritativa por seguridad
				Long ambiente;
				if (facturador.getAmbiente() != null) {
					ambiente = facturador.getAmbiente();
					System.out.println("Ambiente tomado del facturador (BD): " + ambiente
							+ (ambiente == 2L ? " (PRODUCCIÓN)" : " (PRUEBAS)"));
				} else {
					ambiente = entidad.getAmbiente() != null ? entidad.getAmbiente() : 1L;
					System.out.println("⚠ Facturador sin ambiente configurado en BD, usando valor recibido: " + ambiente);
				}
				entidad.setAmbiente(ambiente); // sincronizar el valor correcto en la entidad

				com.saa.model.cxc.PuntoEmision ptoEmision = em.find(com.saa.model.cxc.PuntoEmision.class, entidad.getPtoEmision().getId());
				if (ptoEmision == null)
					throw new IncomeException("Punto de emisión con ID " + entidad.getPtoEmision().getId() + " no encontrado");
				entidad.setPtoEmision(ptoEmision);

				// Cargar Proveedor (Titular) completo desde BD
				if (entidad.getProveedor() != null && entidad.getProveedor().getCodigo() != null) {
					com.saa.model.tsr.Titular proveedor = em.find(com.saa.model.tsr.Titular.class, entidad.getProveedor().getCodigo());
					if (proveedor == null)
						throw new IncomeException("Proveedor con código " + entidad.getProveedor().getCodigo() + " no encontrado");
					entidad.setProveedor(proveedor);
				}

				// Derivar numEstablecimiento y numPtoEmision si no vienen del frontend
				if (entidad.getNumEstablecimiento() == null || entidad.getNumEstablecimiento().isEmpty())
					entidad.setNumEstablecimiento(ptoEmision.getEstablecimiento().getCodigo());
				if (entidad.getNumPtoEmision() == null || entidad.getNumPtoEmision().isEmpty())
					entidad.setNumPtoEmision(ptoEmision.getCodigo());

				String secuencial = obtenerSecuencial(ptoEmision.getId(), tipoComprobante);
				entidad.setSecuencial(secuencial);
				String numero = entidad.getNumEstablecimiento() + "-" + entidad.getNumPtoEmision() + "-" + secuencial;
				entidad.setNumero(numero);
				String clave = generarClaveAcceso(entidad, tipoComprobante, ambiente, tipoEmision, secuencial);
				entidad.setClave(clave);
				entidad.setTipoComprobante(tipoComprobante);
				if (entidad.getEstadoEmision() == null) entidad.setEstadoEmision(1L);
				System.out.println("Número de retención V2 generado: " + numero);
				System.out.println("Clave de acceso generada: " + clave);
			} catch (Exception e) {
				e.printStackTrace();
				throw new IncomeException("Error al generar datos de la retención V2: " + e.getMessage());
			}
		}
		entidad = retencionV2DaoService.save(entidad, entidad.getId());
		return entidad;
	}

	/** Lote 12 (VCN #6): el secuencial lo da el servicio compartido, que bloquea la fila (antes: leer, sumar 1 y escribir sin bloqueo). */
	@jakarta.ejb.EJB
	private com.saa.ejb.cxc.service.SecuencialComprobanteService secuencialComprobanteService;

	private String obtenerSecuencial(Long idPtoEmision, String tipoDoc) throws Exception {
		return secuencialComprobanteService.siguienteSecuencial(idPtoEmision, tipoDoc);
	}

	private String generarClaveAcceso(RetencionV2 retencion, String tipoComprobante, Long ambiente,
			String tipoEmision, String secuencial) {
		DateTimeFormatter formatter = DateTimeFormatter.ofPattern("ddMMyyyy");
		String fechaClave = retencion.getFecha().format(formatter);
		String ruc      = retencion.getFacturador().getNumDoc();
		String codClave = retencion.getFacturador().getCodClave();
		String claveSinDV = fechaClave + tipoComprobante + ruc + ambiente +
				retencion.getNumEstablecimiento() + retencion.getNumPtoEmision() +
				secuencial + codClave + tipoEmision;
		int dv = calcularModulo11(claveSinDV);
		return claveSinDV + dv;
	}

	private int calcularModulo11(String cadena) {
		String invertida = new StringBuilder(cadena).reverse().toString();
		int suma = 0;
		int factor = 2;
		for (int i = 0; i < invertida.length(); i++) {
			suma += Character.getNumericValue(invertida.charAt(i)) * factor;
			factor = (factor == 7) ? 2 : factor + 1;
		}
		int dv = 11 - (suma % 11);
		if (dv == 10) return 1;
		if (dv == 11) return 0;
		return dv;
	}
	@Override
	public List<RetencionV2> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
		List<RetencionV2> result = retencionV2DaoService.selectByCriteria(datos, NombreEntidadesCobro.RETENCION_V2);
		if (result.isEmpty()) {
			throw new IncomeException("Busqueda por criterio RetencionV2 no devolvio ningun registro");
		}
		completarTotalesPorImpuesto(result);
		return result;
	}

	/**
	 * BE-9b (2026-09-21): pone totalRenta / totalIva (DRV2.CODIMPUESTO '1' / '2', valor retenido) en cada
	 * retencion de la lista, con UNA consulta agregada para toda la lista (ver selectTotalesPorImpuesto), no
	 * una por fila. Una retencion sin lineas de ese impuesto queda en 0.0. Otros codigos (p. ej. ISD) no
	 * suman a ninguno: en ese caso totalRenta + totalIva es menor que total.
	 */
	private void completarTotalesPorImpuesto(List<RetencionV2> lista) {
		java.util.Map<Long, double[]> porRetencion = new java.util.HashMap<Long, double[]>();
		List<Long> ids = new java.util.ArrayList<Long>();
		for (RetencionV2 r : lista) {
			ids.add(r.getId());
			porRetencion.put(r.getId(), new double[2]);
		}
		for (Object[] fila : retencionV2DaoService.selectTotalesPorImpuesto(ids)) {
			double[] acumulado = porRetencion.get((Long) fila[0]);
			if (acumulado == null || fila[2] == null) {
				continue;
			}
			String codImpuesto = fila[1] != null ? ((String) fila[1]).trim() : "";
			double valor = ((Number) fila[2]).doubleValue();
			if ("1".equals(codImpuesto)) {
				acumulado[0] += valor;
			} else if ("2".equals(codImpuesto)) {
				acumulado[1] += valor;
			}
		}
		for (RetencionV2 r : lista) {
			double[] acumulado = porRetencion.get(r.getId());
			r.setTotalRenta(Math.round(acumulado[0] * 100.0) / 100.0);
			r.setTotalIva(Math.round(acumulado[1] * 100.0) / 100.0);
		}
	}
	
	@Override
	public String[] generarXMLRetencionV2(String clave, Long ambiente) throws Throwable {
		System.out.println("Ingresa al metodo generarXMLRetencionV2 con clave: " + clave + " y ambiente: " + ambiente);
		try {
			// 1. Obtener la retención V2 por clave
			String sqlRetencion = "SELECT r FROM RetencionV2 r WHERE r.clave = :clave";
			Query queryRetencion = em.createQuery(sqlRetencion);
			queryRetencion.setParameter("clave", clave);
			RetencionV2 retencion = (RetencionV2) queryRetencion.getSingleResult();
			if (retencion == null) throw new IncomeException("RetencionV2 con clave " + clave + " no encontrada");

			Long idRetencion  = retencion.getId();
			Long idFacturador = retencion.getFacturador().getId();

			// 2. Obtener dirección del establecimiento
			String sqlEstab = "SELECT e.direccion FROM PuntoEmision pe JOIN pe.establecimiento e WHERE pe.id = :ptoEmisionId";
			Query queryEstab = em.createQuery(sqlEstab);
			queryEstab.setParameter("ptoEmisionId", retencion.getPtoEmision().getId());
			String dirEstablecimiento = (String) queryEstab.getSingleResult();

			// 3. Obtener documentos sustento agrupados (un registro por numDocReten)
			String sqlDocumentos = "SELECT DISTINCT d.tipoDocReten, d.numDocReten, d.fechaEmiDoc, " +
					"d.docResTotalSinImpuestos, d.docResTotal, d.docResIvaCero, d.docResTotalIva, " +
					"d.docResPorIva, d.docResForPago " +
					"FROM DetalleRetencionV2 d " +
					"WHERE d.retencionV2.id = :retencionId " +
					"ORDER BY d.numDocReten";
			Query queryDocumentos = em.createQuery(sqlDocumentos);
			queryDocumentos.setParameter("retencionId", idRetencion);
			@SuppressWarnings("unchecked")
			List<Object[]> documentos = queryDocumentos.getResultList();

			// 4. Obtener todos los detalles de retención
			String sqlDetalle = "SELECT d FROM DetalleRetencionV2 d WHERE d.retencionV2.id = :retencionId ORDER BY d.id";
			Query queryDetalle = em.createQuery(sqlDetalle);
			queryDetalle.setParameter("retencionId", idRetencion);
			@SuppressWarnings("unchecked")
			List<DetalleRetencionV2> detalles = queryDetalle.getResultList();

			// 5. Generar XML
			String xmlContent = generarXMLContentRetencionV2(retencion, dirEstablecimiento, documentos, detalles, ambiente);

			// 6. Guardar archivo XML
			String pathRelativo = "resources/" + idFacturador + "/rtv2/g/" + clave + ".xml";
			String baseUploadDir = getBaseUploadDirectory();
			String pathAbsoluto  = baseUploadDir + pathRelativo;

			Path path = Paths.get(pathAbsoluto);
			Files.createDirectories(path.getParent());
			Files.write(path, xmlContent.getBytes("UTF-8"));

			System.out.println("✓ XML RetencionV2 generado en: " + pathAbsoluto);
			return new String[]{"OK", pathRelativo, pathAbsoluto};

		} catch (Exception e) {
			e.printStackTrace();
			throw new IncomeException("Error al generar XML RetencionV2: " + e.getMessage());
		}
	}

	/**
	 * Genera el contenido XML de la retención V2 según estándares del SRI v2.0.0.
	 * Basado en gn_xml_rtv2.php.
	 */
	private String generarXMLContentRetencionV2(RetencionV2 retencion, String dirEstablecimiento,
			List<Object[]> documentos, List<DetalleRetencionV2> detalles, Long ambiente) throws Exception {

		StringWriter stringWriter = new StringWriter();
		XMLOutputFactory factory  = XMLOutputFactory.newInstance();
		XMLStreamWriter writer    = factory.createXMLStreamWriter(stringWriter);

		final String TIPO_DOC    = "07";
		final String TIPO_EMISION = "1";
		final String COD_IVA     = "2";
		DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy");

		com.saa.model.cxc.Facturador f  = retencion.getFacturador();
		com.saa.model.tsr.Titular    pr = retencion.getProveedor();

		String obligadoContabilidad = (f.getContabilidad() != null && f.getContabilidad() == 1) ? "SI" : "NO";
		String facturadorTelefono   = nvl(f.getTelefono(), "");
		String facturadorMail       = nvl(f.getMail(), "");
		String proveedorTelefono    = pr != null ? nvl(pr.getTelefono(), "") : "";
		String proveedorMail        = pr != null ? nvl(pr.getEmail(), "")    : "";

		// ── Raíz ──────────────────────────────────────────────────────────────
		writer.writeStartElement("comprobanteRetencion");
		writer.writeAttribute("id", "comprobante");
		writer.writeAttribute("version", "2.0.0");
		writer.writeCharacters("\n");

		// ── infoTributaria ────────────────────────────────────────────────────
		writer.writeCharacters("  ");
		writer.writeStartElement("infoTributaria");
		writer.writeCharacters("\n");
		writeElement(writer, "ambiente",        String.valueOf(ambiente),          4);
		writeElement(writer, "tipoEmision",     TIPO_EMISION,                      4);
		writeElement(writer, "razonSocial",     nvl(f.getRazonSocial(), ""),       4);
		writeElement(writer, "nombreComercial", nvl(f.getNombre(), ""),            4);
		writeElement(writer, "ruc",             nvl(f.getNumDoc(), ""),            4);
		writeElement(writer, "claveAcceso",     nvl(retencion.getClave(), ""),     4);
		writeElement(writer, "codDoc",          TIPO_DOC,                          4);
		writeElement(writer, "estab",           nvl(retencion.getNumEstablecimiento(), ""), 4);
		writeElement(writer, "ptoEmi",          nvl(retencion.getNumPtoEmision(), ""),      4);
		writeElement(writer, "secuencial",      nvl(retencion.getSecuencial(), ""),         4);
		writeElement(writer, "dirMatriz",       nvl(f.getDireccion(), ""),         4);
		if (f.getMicroEmpresa() != null && f.getMicroEmpresa() == 1)
			writeElement(writer, "regimenMicroempresas", "CONTRIBUYENTE RÉGIMEN MICROEMPRESAS", 4);
		if (f.getAgenteRetencion() != null && !f.getAgenteRetencion().isEmpty())
			writeElement(writer, "agenteRetencion", f.getAgenteRetencion(), 4);
		if (f.getRimpe() != null && f.getRimpe() == 1)
			writeElement(writer, "contribuyenteRimpe", "CONTRIBUYENTE RÉGIMEN RIMPE", 4);
		if (f.getPopularRimpe() != null && f.getPopularRimpe() == 1)
			writeElement(writer, "contribuyenteRimpe", "CONTRIBUYENTE NEGOCIO POPULAR - RÉGIMEN RIMPE", 4);
		writer.writeCharacters("  ");
		writer.writeEndElement(); // infoTributaria
		writer.writeCharacters("\n");

		// ── infoCompRetencion ─────────────────────────────────────────────────
		writer.writeCharacters("  ");
		writer.writeStartElement("infoCompRetencion");
		writer.writeCharacters("\n");
		writeElement(writer, "fechaEmision", retencion.getFecha().format(dateFormatter), 4);
		writeElement(writer, "dirEstablecimiento", nvl(dirEstablecimiento, ""), 4);
		if (f.getContribuyenteEspecial() != null && !f.getContribuyenteEspecial().isEmpty())
			writeElement(writer, "contribuyenteEspecial", f.getContribuyenteEspecial(), 4);
		writeElement(writer, "obligadoContabilidad", obligadoContabilidad, 4);
		writeElement(writer, "tipoIdentificacionSujetoRetenido",
				resolverTipoIdentificacionSujetoRetenido(pr), 4);
		writeElement(writer, "parteRel", "NO", 4); // Tabla 14 ATS: NO = no vinculado
		writeElement(writer, "razonSocialSujetoRetenido", pr != null ? com.saa.ejb.cxc.util.NombreTitular.requerido(pr, "sujeto retenido") : "", 4);
		writeElement(writer, "identificacionSujetoRetenido", pr != null ? nvl(pr.getIdentificacion(), "") : "", 4);
		writeElement(writer, "periodoFiscal", nvl(retencion.getPeriodoFiscal(), ""), 4);
		writer.writeCharacters("  ");
		writer.writeEndElement(); // infoCompRetencion
		writer.writeCharacters("\n");

		// ── docsSustento ──────────────────────────────────────────────────────
		writer.writeCharacters("  ");
		writer.writeStartElement("docsSustento");
		writer.writeCharacters("\n");

		// N-8 (c): con saa.sri.retencionSustentoDeLaFactura, codSustento sale del sustento guardado del documento sustento (proveedor y
		// empresa de la retencion). Solo el XML que se genera de aqui en adelante; las retenciones ya autorizadas no se tocan.
		final boolean sustentoDeLaFactura = com.saa.ejb.cxc.util.SustentoRetencion.activa();
		Long idProveedorSustento = (retencion.getProveedor() != null) ? retencion.getProveedor().getCodigo() : null;
		Long idEmpresaSustento = (retencion.getFacturador() != null && retencion.getFacturador().getEmpresa() != null)
				? retencion.getFacturador().getEmpresa().getCodigo() : null;
		for (Object[] doc : documentos) {
			String  tipoDocReten           = (String)  doc[0];
			String  numDocReten            = (String)  doc[1];
			java.time.LocalDate fechaEmiDoc = (java.time.LocalDate) doc[2];
			Double  docResTotalSinImpuestos = (Double)  doc[3];
			Double  docResTotal            = (Double)  doc[4];
			Double  docResIvaCero          = (Double)  doc[5];
			Double  docResTotalIva         = (Double)  doc[6];
			Double  docResPorIva           = (Double)  doc[7];
			String  docResForPago          = (String)  doc[8];

			writer.writeCharacters("    ");
			writer.writeStartElement("docSustento");
			writer.writeCharacters("\n");

			String codSustento = "02"; // Tabla 5 ATS: 02=Factura (valor fijo de siempre)
			if (sustentoDeLaFactura) {
				String guardado = aplicacionPagoCxpService.sustentoDelDocumentoSustento(tipoDocReten, numDocReten,
						idProveedorSustento, idEmpresaSustento);
				codSustento = com.saa.ejb.cxc.util.SustentoRetencion.codigoSustento(true, guardado);
				if (guardado == null || !guardado.trim().equals(codSustento)) {
					System.out.println("Retencion " + retencion.getId() + ": el documento sustento no tiene sustento guardado (o no se"
							+ " pudo ubicar): codSustento 02, como siempre.");
				}
			}
			writeElement(writer, "codSustento",              codSustento, 6);
			writeElement(writer, "codDocSustento",           nvl(tipoDocReten, ""), 6);
			writeElement(writer, "numDocSustento",
					com.saa.ejb.cxc.util.NumeroDocumentoSri.normalizarA15(numDocReten), 6);
			writeElement(writer, "fechaEmisionDocSustento",
					fechaEmiDoc != null ? fechaEmiDoc.format(dateFormatter) : "", 6);
			writeElement(writer, "pagoLocExt",               "01", 6); // Tabla 15 ATS: 01=Residente
			writeElement(writer, "totalSinImpuestos",        fmt(docResTotalSinImpuestos), 6);
			writeElement(writer, "importeTotal",             fmt(docResTotal), 6);

					// impuestosDocSustento — el SRI exige al menos un impuestoDocSustento
					writer.writeCharacters("      ");
					writer.writeStartElement("impuestosDocSustento");
					writer.writeCharacters("\n");

					boolean tieneImpuesto = false;

					if (docResIvaCero != null && docResIvaCero > 0) {
						writeImpuestoDocSustento(writer, COD_IVA, "0", docResIvaCero, "0", 0.0);
						tieneImpuesto = true;
					}
					if (docResTotalIva != null && docResTotalIva > 0) {
						double baseIva = nvl(docResTotalSinImpuestos, 0.0) - nvl(docResIvaCero, 0.0);
						writeImpuestoDocSustento(writer, COD_IVA, COD_POR_IVA_15,
								baseIva, fmt(nvl(docResPorIva, 0.0)), docResTotalIva);
						tieneImpuesto = true;
					}

					// Si no hay IVA, escribir un registro con base = totalSinImpuestos y valor = 0
					// (obligatorio según esquema XSD del SRI para retención v2)
					if (!tieneImpuesto) {
						writeImpuestoDocSustento(writer, COD_IVA, "0",
								nvl(docResTotalSinImpuestos, 0.0), "0", 0.0);
					}

					writer.writeCharacters("      ");
					writer.writeEndElement(); // impuestosDocSustento
					writer.writeCharacters("\n");

			// retenciones — filtradas por numDocReten del documento sustento actual
			writer.writeCharacters("      ");
			writer.writeStartElement("retenciones");
			writer.writeCharacters("\n");
			for (DetalleRetencionV2 det : detalles) {
				if (numDocReten != null && numDocReten.equals(det.getNumDocReten())) {
					writer.writeCharacters("        ");
					writer.writeStartElement("retencion");
					writer.writeCharacters("\n");
					writeElement(writer, "codigo",            nvl(det.getCodImpuesto(), ""),  10);
					writeElement(writer, "codigoRetencion",   nvl(det.getCodRetencion(), ""), 10);
					writeElement(writer, "baseImponible",     fmt(det.getBaseImponible()),     10);
					writeElement(writer, "porcentajeRetener", fmt(det.getPorcentajeReten()),   10);
					writeElement(writer, "valorRetenido",     fmt(det.getValorReten()),        10);
					writer.writeCharacters("        ");
					writer.writeEndElement(); // retencion
					writer.writeCharacters("\n");
				}
			}
			writer.writeCharacters("      ");
			writer.writeEndElement(); // retenciones
			writer.writeCharacters("\n");

			// pagos
			writer.writeCharacters("      ");
			writer.writeStartElement("pagos");
			writer.writeCharacters("\n");
			writer.writeCharacters("        ");
			writer.writeStartElement("pago");
			writer.writeCharacters("\n");
			writeElement(writer, "formaPago", nvl(docResForPago, "01"), 10);
			writeElement(writer, "total",     fmt(docResTotal),         10);
			writer.writeCharacters("        ");
			writer.writeEndElement(); // pago
			writer.writeCharacters("\n");
			writer.writeCharacters("      ");
			writer.writeEndElement(); // pagos
			writer.writeCharacters("\n");

			writer.writeCharacters("    ");
			writer.writeEndElement(); // docSustento
			writer.writeCharacters("\n");
		}

		writer.writeCharacters("  ");
		writer.writeEndElement(); // docsSustento
		writer.writeCharacters("\n");

		// ── infoAdicional ─────────────────────────────────────────────────────
		writer.writeCharacters("  ");
		writer.writeStartElement("infoAdicional");
		writer.writeCharacters("\n");
		writer.writeCharacters("    ");
		writer.writeStartElement("campoAdicional");
		writer.writeAttribute("nombre", "Datos Adicionales");
		writer.writeCharacters("Soporte[" + facturadorTelefono + " - " + facturadorMail + "] " +
				"Contacto Cliente[" + proveedorTelefono + " - " + proveedorMail + "] " +
				"Observacion[" + nvl(retencion.getObservacion(), "") + "]");
		writer.writeEndElement();
		writer.writeCharacters("\n");

		// ÍTEM 17 (2026-09-10): Resolución NAC-DGERCGC26-00000027 -- obligatorio desde el
		// 26-sep-2026 en TODO comprobante electrónico. Ver com.saa.ejb.cxc.util.ProveedorSistemaSri.
		writer.writeCharacters("    ");
		writer.writeStartElement("campoAdicional");
		writer.writeAttribute("nombre", com.saa.ejb.cxc.util.ProveedorSistemaSri.CAMPO_RUC_PROVEEDOR);
		writer.writeCharacters(com.saa.ejb.cxc.util.ProveedorSistemaSri.RUC_PROVEEDOR_SISTEMA);
		writer.writeEndElement();
		writer.writeCharacters("\n");

		writer.writeCharacters("  ");
		writer.writeEndElement(); // infoAdicional
		writer.writeCharacters("\n");

		writer.writeEndElement(); // comprobanteRetencion
		writer.writeEndDocument();
		writer.close();

		return stringWriter.toString();
	}
	
	private void writeElement(XMLStreamWriter writer, String name, String value, int indent) throws Exception {
		for (int i = 0; i < indent / 2; i++) writer.writeCharacters("  ");
		writer.writeStartElement(name);
		writer.writeCharacters(value != null ? value : "");
		writer.writeEndElement();
		writer.writeCharacters("\n");
	}

	private void writeImpuestoDocSustento(XMLStreamWriter writer, String codigo, String codigoPorcentaje,
			Double baseImponible, String tarifa, Double valorImpuesto) throws Exception {
		writer.writeCharacters("        ");
		writer.writeStartElement("impuestoDocSustento");
		writer.writeCharacters("\n");
		writeElement(writer, "codImpuestoDocSustento", codigo,               10);
		writeElement(writer, "codigoPorcentaje",        codigoPorcentaje,     10);
		writeElement(writer, "baseImponible",            fmt(baseImponible),   10);
		writeElement(writer, "tarifa",                   tarifa,               10);
		writeElement(writer, "valorImpuesto",            fmt(valorImpuesto),   10);
		writer.writeCharacters("        ");
		writer.writeEndElement();
		writer.writeCharacters("\n");
	}

	/**
	 * ÍTEM 13 (2026-09-09), caso real medido contra la base: retención 216, titular 152
	 * (JARAMILLO MATIZ DIANA ELIZABETH). El catálogo de rubro 36 estaba PERFECTO y el titular
	 * estaba BIEN clasificado ({@code rubroTipoIdentificacionH}=2=RUC, identificación de 13
	 * dígitos) -- pero {@code rubroTipoIdentificacionP} venía NULL, y el código exigía las DOS
	 * no nulas antes de leer la H. Resultado: cayó al default {@code "05"} (cédula) para un RUC,
	 * y el SRI rechazó el comprobante: <i>"La longitud del número de cédula debe ser 10"</i>.
	 *
	 * <p><b>{@code rubroTipoIdentificacionP} (TTLRRYYB) vale SIEMPRE {@link Rubros#TIPO_IDENTIFICACION}
	 * (36) para todos los titulares</b> -- es un literal sin información propia, y por lo tanto
	 * NUNCA debe condicionar si se lee o no el detalle real ({@code rubroTipoIdentificacionH},
	 * TTLRRZZB). Si P viene con un valor se usa igual (por si alguna vez llevara otro rubro);
	 * si viene nulo, se usa la constante -- P nulo JAMÁS bloquea la lectura de H.
	 *
	 * <p>Nunca se emite un valor adivinado: si el catálogo resuelve cédula o RUC pero la
	 * longitud de la identificación no acompaña, o si no hay catálogo NI longitud reconocible,
	 * se lanza {@link IncomeException} en vez de forzar un valor. Es preferible no emitir a
	 * emitir mal -- un comprobante que el SRI acepta con el tipo equivocado queda mal declarado
	 * sin que nadie se entere. Esto es lo que distingue al caso real (RUC bien clasificado, 13
	 * dígitos: pasa) de los dos titulares sucios conocidos y sin corregir -- id 92 "SUPER PACO"
	 * con identificación "PA-CO COMERCIAL E IN", id 153 "CLIENTES A JULIO 2026" con "99999999":
	 * los dos deben fallar claro, nunca emitirse a medias.
	 */
	private String resolverTipoIdentificacionSujetoRetenido(com.saa.model.tsr.Titular pr) {
		if (pr == null) {
			throw new IncomeException("La retención no tiene proveedor (sujeto retenido) asignado.");
		}
		String nombre = nvl(com.saa.ejb.cxc.util.NombreTitular.de(pr), "(sin nombre)");
		String identificacion = nvl(pr.getIdentificacion(), "");
		int largo = identificacion.replaceAll("\\D", "").length();

		String porCatalogo = null;
		if (pr.getRubroTipoIdentificacionH() != null) {
			long rubroP = pr.getRubroTipoIdentificacionP() != null
					? pr.getRubroTipoIdentificacionP().longValue() : Rubros.TIPO_IDENTIFICACION;
			try {
				String valorAlfa = detalleRubroService.selectValorStringByRubAltDetAlt(
						(int) rubroP, pr.getRubroTipoIdentificacionH().intValue());
				if (valorAlfa != null && !valorAlfa.isEmpty()) {
					// SRI exige siempre 2 dígitos: "04", "05", "06", "08". Si el rubro devuelve
					// "4" se convierte a "04".
					porCatalogo = valorAlfa.length() == 1 ? "0" + valorAlfa : valorAlfa;
				}
			} catch (Throwable e) {
				// No termina en un default silencioso: si falla el catálogo, cae al respaldo
				// por longitud de más abajo, que a su vez lanza si tampoco puede resolver.
				System.err.println("⚠ No se pudo resolver tipoIdentificacionSujetoRetenido por catálogo "
						+ "para el proveedor " + pr.getCodigo() + " (" + nombre + "): " + e.getMessage());
			}
		}

		// Coherencia (ÍTEM 13.4): si el catálogo dice cédula o RUC, la longitud tiene que
		// acompañar. No se verifica pasaporte/exterior: no tienen un largo fijo conocido.
		if ("05".equals(porCatalogo) && largo != 10) {
			throw new IncomeException("El proveedor " + pr.getCodigo() + " (" + nombre + ") tiene tipo "
					+ "de identificación CÉDULA según el catálogo, pero su identificación ('"
					+ identificacion + "') tiene " + largo + " dígitos, no 10. No se emite el "
					+ "comprobante: corrija el tipo de identificación o la identificación del "
					+ "proveedor antes de reintentar.");
		}
		if ("04".equals(porCatalogo) && largo != 13) {
			throw new IncomeException("El proveedor " + pr.getCodigo() + " (" + nombre + ") tiene tipo "
					+ "de identificación RUC según el catálogo, pero su identificación ('"
					+ identificacion + "') tiene " + largo + " dígitos, no 13. No se emite el "
					+ "comprobante: corrija el tipo de identificación o la identificación del "
					+ "proveedor antes de reintentar.");
		}
		if (porCatalogo != null) {
			return porCatalogo;
		}

		// Respaldo por longitud, sólo si el catálogo no resolvió nada (H nulo, o la consulta
		// falló). OJO EL SENTIDO, medido contra la respuesta real del SRI: 10 dígitos -> cédula
		// "05"; 13 -> RUC "04". Ningún otro largo tiene respaldo -- se avisa, no se adivina.
		if (largo == 10) {
			return "05";
		}
		if (largo == 13) {
			return "04";
		}
		throw new IncomeException("No se pudo determinar el tipo de identificación del proveedor "
				+ pr.getCodigo() + " (" + nombre + ", identificación '" + identificacion + "'): el "
				+ "catálogo no lo resolvió y la identificación no tiene la longitud de cédula (10) ni "
				+ "de RUC (13). No se emite el comprobante con un valor adivinado.");
	}

	private String nvl(String value, String defaultValue) {
		return value != null ? value : defaultValue;
	}

	private double nvl(Double value, double defaultValue) {
		return value != null ? value : defaultValue;
	}


	// =========================================================================
	// Etapas transaccionales independientes del proceso de emisión
	// -------------------------------------------------------------------------
	// El proceso completo NO puede correr en una sola transacción: el envío al
	// SRI es irreversible, así que un fallo posterior (asiento contable, cruce
	// con la factura) jamás debe reversar la retención ya autorizada.
	//
	// Cada etapa se invoca a través de self() para que el contenedor aplique el
	// @TransactionAttribute — una llamada directa a this.metodo() se salta los
	// interceptores y correría en la transacción del llamador, que es justo lo
	// que provocaba el rollback total.
	// =========================================================================

	/**
	 * Referencia al propio bean pasando por el contenedor, para que los
	 * @TransactionAttribute de las etapas se apliquen de verdad.
	 * @return : Vista local de este mismo EJB
	 */
	private RetencionV2Service self() {
		return sessionContext.getBusinessObject(RetencionV2Service.class);
	}

	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
	public RetencionV2 grabarRetencionV2ConDetalles(RetencionV2 retencion,
			List<DetalleRetencionV2> detalles) throws Throwable {
		System.out.println("Ingresa al metodo grabarRetencionV2ConDetalles");

		// Cabecera, detalles y consumo del secuencial son un todo: si algo falla
		// no puede quedar el número consumido sin retención.
		try {
			RetencionV2 grabada = this.saveSingle(retencion);

			if (detalles != null && !detalles.isEmpty()) {
				System.out.println("Grabando " + detalles.size() + " detalles de retención V2...");
				for (DetalleRetencionV2 detalle : detalles) {
					detalle.setRetencionV2(grabada);
					if (detalle.getEstado() == null) {
						detalle.setEstado(Long.valueOf(Estado.ACTIVO));
					}
					em.persist(detalle);
				}
			}
			em.flush();
			System.out.println("✓ Retención V2 y detalles confirmados en BD. Id: " + grabada.getId());
			return grabada;
		} catch (Throwable e) {
			sessionContext.setRollbackOnly();
			throw e;
		}
	}

	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
	public java.util.Map<String, Object> generarContabilidadRetencionV2(Long idRetencion) throws Throwable {
		System.out.println("Ingresa al metodo generarContabilidadRetencionV2 con id: " + idRetencion);

		java.util.Map<String, Object> resultado = new java.util.HashMap<>();
		resultado.put("generado", false);
		resultado.put("aplica", false);

		RetencionV2 retencion = em.find(RetencionV2.class, idRetencion);
		if (retencion == null) {
			throw new IncomeException("Retención V2 con ID " + idRetencion + " no encontrada.");
		}

		// El facturador manda: sin generación contable configurada no hay asiento.
		if (retencion.getFacturador() == null
				|| retencion.getFacturador().getEmpresa() == null
				|| !com.saa.ejb.cxc.util.GeneraConta.asienta(retencion.getFacturador())) {
			System.out.println("ℹ El facturador no genera contabilidad: se omite el asiento.");
			return resultado;
		}
		resultado.put("aplica", true);

		// Idempotente: si ya tiene asiento no se vuelve a generar.
		if (retencion.getAsiento() != null) {
			resultado.put("yaExistia", true);
			resultado.put("idAsiento", retencion.getAsiento().getCodigo());
			resultado.put("numeroAlterno", retencion.getAsiento().getNumeroAlterno());
			System.out.println("ℹ La retención V2 ya tiene asiento: "
					+ retencion.getAsiento().getNumeroAlterno());
			return resultado;
		}

		Long idEmpresa = retencion.getFacturador().getEmpresa().getCodigo();
		java.time.LocalDate fechaAsiento = (retencion.getFecha() != null)
				? retencion.getFecha().toLocalDate() : java.time.LocalDate.now();
		// Pedido del usuario (2026-09-25): la observación del asiento ya NO lleva
		// el número de autorización. Sigue guardado en RetencionV2.autorizacion y
		// se sigue usando en el ATS, el RIDE y los cuadres — sólo se saca de acá.
		String obsAsiento = "Retención V2 N° " + nvl(retencion.getNumero(), retencion.getClave())
				+ observacionDocumentoOrigen(retencion.getId())
				+ " | Proveedor: " + (retencion.getProveedor() != null
						? com.saa.ejb.cxc.util.NombreTitular.de(retencion.getProveedor()) : "");
		String usuarioAsiento = usuarioValidacionService.validar(retencion.getUsuario());

		// La etapa es atómica: si algo falla no puede quedar medio asiento. Se
		// marca el rollback a mano porque IncomeException es una application
		// exception y por sí sola no reversaría esta transacción.
		try {
			com.saa.model.cnt.Asiento asientoGenerado =
					asientoContableService.generarAsientoRetencionV2(
							retencion.getId(), idEmpresa,
							TipoAsientos.RETENCIONES_EMITIDAS_V2,
							fechaAsiento, obsAsiento, usuarioAsiento);

			// Vincular el asiento a la retención V2 (igual que Factura, NotaDebito, NotaCredito)
			com.saa.model.cnt.Asiento asientoAttached =
					em.find(com.saa.model.cnt.Asiento.class, asientoGenerado.getCodigo());
			if (asientoAttached == null) {
				asientoAttached = em.merge(asientoGenerado);
			}
			retencion.setAsiento(asientoAttached);
			retencionV2DaoService.save(retencion, retencion.getId());
			em.flush();

			resultado.put("generado", true);
			resultado.put("idAsiento", asientoAttached.getCodigo());
			resultado.put("numeroAlterno", asientoAttached.getNumeroAlterno());
			System.out.println("✓ Asiento contable generado: " + asientoAttached.getNumeroAlterno());
		} catch (Throwable e) {
			sessionContext.setRollbackOnly();
			throw e;
		}
		return resultado;
	}

	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
	public java.util.Map<String, Object> aplicarPagoRetencionV2(Long idRetencion) throws Throwable {
		System.out.println("Ingresa al metodo aplicarPagoRetencionV2 con id: " + idRetencion);

		java.util.Map<String, Object> resultado = new java.util.HashMap<>();
		resultado.put("aplicado", false);

		RetencionV2 retencion = em.find(RetencionV2.class, idRetencion);
		if (retencion == null) {
			throw new IncomeException("Retención V2 con ID " + idRetencion + " no encontrada.");
		}

		// Retención de total 0,00 (p. ej. un código al 0%): no hay nada que cruzar contra la
		// factura, con o sin asiento — va ANTES del chequeo de asiento a propósito.
		// docs/logica-negocio/cxc/PLAN-RETENCION-SOBRE-NOTA-DE-VENTA.md §6.1 (BE-9): antes esto
		// llegaba a nuevaAplicacion, que rechaza con "El monto a aplicar no puede ser cero" — un
		// error real para un caso que no lo es.
		double total = retencion.getTotal() != null ? retencion.getTotal() : 0.0;
		if (Math.abs(total) < 0.005) {
			resultado.put("sinMontoACruzar", true);
			System.out.println("ℹ Retención V2 " + idRetencion
					+ " con total 0,00: no hay cruce que registrar contra la factura.");
			return resultado;
		}

		if (retencion.getAsiento() == null) {
			throw new IncomeException("La retención V2 " + idRetencion + " no tiene asiento contable: "
					+ "no se puede registrar el cruce con la factura de compra.");
		}
		if (retencion.getFacturador() == null || retencion.getFacturador().getEmpresa() == null) {
			throw new IncomeException("La retención V2 " + idRetencion
					+ " no tiene empresa contable configurada en el facturador.");
		}

		// Idempotente: si el cruce ya está registrado no se duplica.
		List<com.saa.model.cxp.AplicacionPagoCxp> existentes =
				aplicacionPagoCxpDaoService.selectActivasByDocumento("RETENCION_V2", idRetencion);
		if (existentes != null && !existentes.isEmpty()) {
			resultado.put("yaExistia", true);
			resultado.put("idAplicacion", existentes.get(0).getId());
			System.out.println("ℹ El cruce con la factura ya estaba registrado: id="
					+ existentes.get(0).getId());
			return resultado;
		}

		Long idEmpresa = retencion.getFacturador().getEmpresa().getCodigo();
		String usuario = usuarioValidacionService.validar(retencion.getUsuario());

		// Etapa atómica: o queda el cruce completo con el saldo de la factura
		// recalculado, o no queda nada. Sólo esta transacción se reversa.
		try {
			com.saa.model.cxp.AplicacionPagoCxp aplicacion =
					aplicacionPagoCxpService.aplicarRetencionEmitida(
							retencion, retencion.getAsiento(), idEmpresa, usuario);

			resultado.put("aplicado", true);
			resultado.put("idAplicacion", aplicacion.getId());
			if (aplicacion.getFacturaCompra() != null) {
				resultado.put("idFactura", aplicacion.getFacturaCompra().getId());
			}
			System.out.println("✓ Cruce con la factura de compra registrado: id=" + aplicacion.getId());
		} catch (Throwable e) {
			sessionContext.setRollbackOnly();
			throw e;
		}
		return resultado;
	}

	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
	public void eliminarRetencionV2NoEmitida(Long idRetencion) throws Throwable {
		System.out.println("Ingresa al metodo eliminarRetencionV2NoEmitida con id: " + idRetencion);
		if (idRetencion == null) {
			return;
		}
		em.createQuery("delete from DetalleRetencionV2 d where d.retencionV2.id = :idRetencion")
				.setParameter("idRetencion", idRetencion).executeUpdate();
		em.createQuery("delete from PathRetencionV2 p where p.retencionV2.id = :idRetencion")
				.setParameter("idRetencion", idRetencion).executeUpdate();
		em.createQuery("delete from RetencionV2 r where r.id = :idRetencion")
				.setParameter("idRetencion", idRetencion).executeUpdate();
		em.flush();
		System.out.println("✓ Retención V2 " + idRetencion + " eliminada (nunca llegó al SRI).");
	}

	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
	public boolean marcarRetencionV2Autorizada(Long idRetencion, String numeroAutorizacion,
			String fechaAutorizacion, String comprobanteXML) throws Throwable {
		System.out.println("Ingresa al metodo marcarRetencionV2Autorizada con id: " + idRetencion);

		RetencionV2 retencion = em.find(RetencionV2.class, idRetencion);
		if (retencion == null) {
			throw new IncomeException("Retención V2 con ID " + idRetencion + " no encontrada.");
		}
		com.saa.ejb.cxc.util.ComprobanteAnulado.exigirNoAnulado(retencion.getEstado(), retencion.getEstadoEmision(), "la retención");
		if (Long.valueOf(5L).equals(retencion.getEstado())) {
			System.out.println("ℹ Retención V2 ya estaba en estado 5 (autorizada).");
			return false;
		}

		retencion.setEstado(5L);
		retencion.setEstadoEmision(1L);
		if (numeroAutorizacion != null && !numeroAutorizacion.isEmpty()) {
			retencion.setAutorizacion(numeroAutorizacion);
		}
		if (fechaAutorizacion != null && !fechaAutorizacion.isEmpty()) {
			retencion.setFechaAutorizacion(parseFechaAutorizacion(fechaAutorizacion));
		}

		Long idFacturador = (retencion.getFacturador() != null) ? retencion.getFacturador().getId() : null;
		if (comprobanteXML != null && !comprobanteXML.isEmpty() && idFacturador != null) {
			try {
				String resourcesPath = getBaseUploadDirectory() + "resources/" + idFacturador;
				Path pathAutorizado = Paths.get(resourcesPath + "/docs/a/" + retencion.getClave() + ".xml");
				Files.createDirectories(pathAutorizado.getParent());
				Files.write(pathAutorizado, comprobanteXML.getBytes("UTF-8"));
				PathRetencionV2 pathA = new PathRetencionV2();
				pathA.setRetencionV2(retencion);
				pathA.setPath("resources/" + idFacturador + "/docs/a/" + retencion.getClave() + ".xml");
				pathA.setAlterno(5L);
				pathRetencionV2DaoService.save(pathA, null);
				System.out.println("✓ XML autorizado guardado en disco.");
			} catch (Exception xmlEx) {
				System.err.println("⚠ Error guardando XML autorizado: " + xmlEx.getMessage());
			}
		}

		retencionV2DaoService.save(retencion, retencion.getId());
		em.flush();
		System.out.println("✓ Retención V2 actualizada a estado AUTORIZADA (5). Aut: " + numeroAutorizacion);
		return true;
	}

	/**
	 * Construye el fragmento de observación con el número de los documentos
	 * origen (documentos sustento retenidos) para incluirlo en la observación
	 * del asiento contable.
	 * Los documentos sustento están en los detalles de la retención
	 * (NUMDOCRETEN); si hay varios se listan separados por coma.
	 * No interrumpe la generación del asiento: ante cualquier error devuelve
	 * cadena vacía.
	 * @param idRetencionV2 : Id de la retención V2
	 * @return : " | Doc. origen: XXX-XXX-XXXXXXXXX" o cadena vacía si no hay dato
	 */
	@SuppressWarnings("unchecked")
	private String observacionDocumentoOrigen(Long idRetencionV2) {
		if (idRetencionV2 == null) {
			return "";
		}
		try {
			List<String> documentos = em.createQuery(
					"SELECT DISTINCT d.numDocReten FROM DetalleRetencionV2 d "
					+ "WHERE d.retencionV2.id = :idRetencion "
					+ "AND d.numDocReten IS NOT NULL "
					+ "ORDER BY d.numDocReten")
					.setParameter("idRetencion", idRetencionV2)
					.getResultList();
			StringBuilder origen = new StringBuilder();
			for (String documento : documentos) {
				if (documento == null || documento.trim().isEmpty()) {
					continue;
				}
				if (origen.length() > 0) {
					origen.append(", ");
				}
				origen.append(documento.trim());
			}
			if (origen.length() == 0) {
				return "";
			}
			return " | Doc. origen: " + origen;
		} catch (Exception e) {
			System.err.println("⚠ No se pudo obtener el documento origen de la retención V2 "
					+ idRetencionV2 + ": " + e.getMessage());
			return "";
		}
	}

	private String fmt(Double value) {
		if (value == null) return "0.00";
		return String.format(java.util.Locale.US, "%.2f", value);
	}

	private String fmt(double value) {
		return String.format(java.util.Locale.US, "%.2f", value);
	}

	private String getBaseUploadDirectory() {
		String uploadDir = System.getProperty("saa.upload.dir");
		if (uploadDir != null && !uploadDir.trim().isEmpty()) {
			return uploadDir.endsWith("/") || uploadDir.endsWith("\\") ? uploadDir : uploadDir + "/";
		}
		uploadDir = System.getenv("SAA_UPLOAD_DIR");
		if (uploadDir != null && !uploadDir.trim().isEmpty()) {
			return uploadDir.endsWith("/") || uploadDir.endsWith("\\") ? uploadDir : uploadDir + "/";
		}
		String userHome = System.getProperty("user.home");
		String osName   = System.getProperty("os.name").toLowerCase();
		return osName.contains("windows") ? userHome + "/saa-uploads/" : "/opt/saa-uploads/";
	}
	
	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
	public java.util.Map<String, Object> autorizarRetencionV2(Long idFacturador, Long ambiente, Long conectaSRI, String clave,
			Long codigoRetencion, String xml, String destinatario, String pathLogo) throws Throwable {
		com.saa.model.cxc.RetencionV2 aAutorizar = codigoRetencion != null ? em.find(com.saa.model.cxc.RetencionV2.class, codigoRetencion) : null;
		if (aAutorizar != null) {
			com.saa.ejb.cxc.util.ComprobanteAnulado.exigirNoAnulado(aAutorizar.getEstado(), aAutorizar.getEstadoEmision(), "la retención");
		}

		System.out.println("Ingresa al metodo autorizarRetencionV2 con clave: " + clave);
		
		String respuesta = "";
		byte[] pdfBytesGenerado = null; // Variable para retornar los bytes del PDF
		String baseUploadDir = getBaseUploadDirectory();
		String resourcesPath = baseUploadDir + "resources/" + idFacturador;
		
		try {
			// 1. Grabar XML firmado TAL CUAL viene (NO modificar nada post-firma)
			Path pathFirmado = Paths.get(resourcesPath + "/rtv2/f/" + clave + ".xml");
			Files.createDirectories(pathFirmado.getParent());
			Files.write(pathFirmado, xml.getBytes("UTF-8"));
			
			// 2. Insertar path firmado en tabla prt2 (alterno=3)
			PathRetencionV2 pathF = new PathRetencionV2();
			RetencionV2 retencion = retencionV2DaoService.selectById(codigoRetencion, NombreEntidadesCobro.RETENCION_V2);
			pathF.setRetencionV2(retencion);
			pathF.setPath("resources/" + idFacturador + "/rtv2/f/" + clave + ".xml");
			pathF.setAlterno(3L);
			pathRetencionV2DaoService.save(pathF, null);
			
			// 3. Actualizar estado a FIRMADA (estado=3)
			retencion.setEstado(3L);
			retencionV2DaoService.save(retencion, retencion.getId());
			
			if (conectaSRI == 1) {
				String urlWS1 = ambiente == 1 
						? "https://celcer.sri.gob.ec/comprobantes-electronicos-ws/RecepcionComprobantesOffline?wsdl"
						: "https://cel.sri.gob.ec/comprobantes-electronicos-ws/RecepcionComprobantesOffline?wsdl";
				
				try {
					Path logWS1 = Paths.get(resourcesPath + "/rtv2/e/" + clave + ".txt");
					Files.createDirectories(logWS1.getParent());
					PrintWriter logWriter1 = new PrintWriter(new FileWriter(logWS1.toFile()));
					
					byte[] bytesXMLFirmado = Files.readAllBytes(pathFirmado);
					String estadoRecepcion = llamarRecepcionSRI(urlWS1, bytesXMLFirmado, logWriter1);
					
					logWriter1.close();
					
					Path pathEnviado = Paths.get(resourcesPath + "/rtv2/e/" + clave + ".xml");
					Files.write(pathEnviado, bytesXMLFirmado);
					
					PathRetencionV2 pathE = new PathRetencionV2();
					pathE.setRetencionV2(retencion);
					pathE.setPath("resources/" + idFacturador + "/rtv2/e/" + clave + ".xml");
					pathE.setAlterno(4L);
					pathRetencionV2DaoService.save(pathE, null);
					
					retencion.setEstado(4L);
					retencionV2DaoService.save(retencion, retencion.getId());
					
					if ("RECIBIDA".equals(estadoRecepcion)) {
						Thread.sleep(2000);
						
						String urlWS2 = ambiente == 1
								? "https://celcer.sri.gob.ec/comprobantes-electronicos-ws/AutorizacionComprobantesOffline?wsdl"
								: "https://cel.sri.gob.ec/comprobantes-electronicos-ws/AutorizacionComprobantesOffline?wsdl";
						
						try {
							ResultadoAutorizacion resultado = llamarAutorizacionConReintentos(urlWS2, clave);
							
							if ("AUTORIZADO".equals(resultado.estado)) {
								Path logWS2A = Paths.get(resourcesPath + "/rtv2/a/" + clave + ".txt");
								Files.createDirectories(logWS2A.getParent());
								PrintWriter logWriter2 = new PrintWriter(new FileWriter(logWS2A.toFile()));
								logWriter2.println("Respuesta WS2: " + resultado.respuestaCompleta);
								logWriter2.close();
								
								Path pathAutorizado = Paths.get(resourcesPath + "/rtv2/a/" + clave + ".xml");
								Files.write(pathAutorizado, resultado.comprobanteXML.getBytes("UTF-8"));
								
								PathRetencionV2 pathA = new PathRetencionV2();
								pathA.setRetencionV2(retencion);
								pathA.setPath("resources/" + idFacturador + "/rtv2/a/" + clave + ".xml");
								pathA.setAlterno(5L);
								pathRetencionV2DaoService.save(pathA, null);
								
								retencion.setEstado(5L);
								retencion.setEstadoEmision(1L);
								retencion.setAutorizacion(resultado.numeroAutorizacion);
								retencion.setFechaAutorizacion(parseFechaAutorizacion(resultado.fechaAutorizacion));
								retencionV2DaoService.save(retencion, retencion.getId());
								
								respuesta = resultado.estado;
								
							// Generar PDF RIDE de la retención V2 autorizada
							try {
								java.util.Map<String, Object> pdfParams = new java.util.HashMap<>();
								// CRÍTICO: P_ID_RETENCION_V2 es el parámetro que usa el JRXML
								// en su cláusula WHERE para obtener todos los datos.
								pdfParams.put("P_ID_RETENCION_V2", retencion.getId());
								byte[] pdfBytes = reporteService.generarReporte(
										"cxc", "RPRT_RIDE_RETENCION_V2", pdfParams, "PDF");
								if (pdfBytes != null && pdfBytes.length > 0) {
									Path pathPdf = Paths.get(resourcesPath + "/rtv2/a/" + clave + ".pdf");
									Files.write(pathPdf, pdfBytes);
									PathRetencionV2 pathPdfRec = new PathRetencionV2();
									pathPdfRec.setRetencionV2(retencion);
									pathPdfRec.setPath("resources/" + idFacturador + "/rtv2/a/" + clave + ".pdf");
									pathPdfRec.setAlterno(7L); // 7 = PDF RIDE
									pathRetencionV2DaoService.save(pathPdfRec, null);
									// Guardar los bytes del PDF para retornarlos
									pdfBytesGenerado = pdfBytes;
									System.out.println("✓ PDF RIDE retención V2 generado: " + pathPdf);
								}
							} catch (Exception pdfEx) {
								System.err.println("⚠ Error generando PDF retención V2 (no crítico): " + pdfEx.getMessage());
								pdfEx.printStackTrace();
							}

								if (ambiente == 2) {
									String sqlUpdate = "UPDATE Facturador f SET f.docEmitidos = COALESCE(f.docEmitidos, 0) + 1 WHERE f.id = :idFacturador";
									Query updateQuery = em.createQuery(sqlUpdate);
									updateQuery.setParameter("idFacturador", idFacturador);
									updateQuery.executeUpdate();
								}
								
							} else {
								Path logWS2N = Paths.get(resourcesPath + "/rtv2/n/" + clave + ".txt");
								Files.createDirectories(logWS2N.getParent());
								PrintWriter logWriter2N = new PrintWriter(new FileWriter(logWS2N.toFile()));
								logWriter2N.println("Respuesta WS2: " + resultado.respuestaCompleta);
								logWriter2N.close();
								
								if (resultado.comprobanteXML != null) {
									Path pathNoAutorizado = Paths.get(resourcesPath + "/rtv2/n/" + clave + ".xml");
									Files.write(pathNoAutorizado, resultado.comprobanteXML.getBytes("UTF-8"));
									
									PathRetencionV2 pathN = new PathRetencionV2();
									pathN.setRetencionV2(retencion);
									pathN.setPath("resources/" + idFacturador + "/rtv2/n/" + clave + ".xml");
									pathN.setAlterno(6L);
									pathRetencionV2DaoService.save(pathN, null);
								}
								
								if (!com.saa.ejb.cxc.util.EstadoSri.esPendiente(resultado.estado)) { // Lote 12 (VCN #8): una respuesta intermedia no es un rechazo; queda en 4 y se completa con la consulta
									retencion.setEstado(6L);
									retencion.setEstadoEmision(2L);
								}
								retencionV2DaoService.save(retencion, retencion.getId());
								
								respuesta = "Estado: " + resultado.estado + 
										" Id: " + nvl(resultado.mensajeId, "") +
										" Mensaje: " + nvl(resultado.mensaje, "") +
										" / " + nvl(resultado.informacionAdicional, "");
							}
							
						} catch (Exception e) {
							Path logWS2Error = Paths.get(resourcesPath + "/rtv2/n/" + clave + ".txt");
							Files.createDirectories(logWS2Error.getParent());
							PrintWriter logWriter2E = new PrintWriter(new FileWriter(logWS2Error.toFile()));
							logWriter2E.println("Error al llamar SRI_2: " + e.getMessage());
							e.printStackTrace(logWriter2E);
							logWriter2E.close();
							
							Files.copy(pathFirmado, Paths.get(resourcesPath + "/rtv2/n/" + clave + ".xml"));
							
							// Lote 12 (VCN #8): un error de red no es un rechazo del SRI; el comprobante queda como esta (pendiente) y se completa con la consulta de estado.
							retencionV2DaoService.save(retencion, retencion.getId());
							
							respuesta = "Error al llamar SRI_2: " + e.getMessage();
						}
						
					} else {
						respuesta = "Estado: " + estadoRecepcion;
						
						if (estadoRecepcion != null && estadoRecepcion.contains("CLAVE ACCESO REGISTRADA")) {
							// Lote 12 (VCN #8): no se marca autorizada con una fecha inventada; la autorizacion real se obtiene consultando el estado.
							System.out.println(">>> Clave ya registrada en el SRI: se completa la autorizacion con la consulta de estado.");
							respuesta = "Clave de acceso ya registrada en el SRI: consulte el estado para completar la autorizacion.";
						}
					}
					
				} catch (Exception e) {
					respuesta = "Error al llamar SRI_1: " + e.getMessage();
					e.printStackTrace();
				}
				
			} else {
				respuesta = "Retencion Generada pero no enviada";
			}
			
		} catch (Exception e) {
			e.printStackTrace();
			throw new IncomeException("Error en autorizarRetencionV2: " + e.getMessage());
		}
		
		// Retornar mapa con mensaje y bytes del PDF
		java.util.Map<String, Object> resultadoFinal = new java.util.HashMap<>();
		resultadoFinal.put("mensaje", respuesta);
		resultadoFinal.put("pdfBytes", pdfBytesGenerado);
		return resultadoFinal;
	}

	/**
	 * ÍTEM 12/15 (docs/logica-negocio/cxc/API-REENVIAR-RETENCION-AL-SRI.md), encargo
	 * 2026-09-09. Reenvía al SRI una retención V2 atascada en un estado intermedio.
	 * <p>
	 * ⛔ <b>El estado 6 se trata DISTINTO de 3/4, y no es un descuido -- es la corrección del
	 * ítem 15 a un error del propio contrato del ítem 12.</b> No unificar las dos ramas:
	 * <ul>
	 * <li><b>3 (firmada) y 4 (enviada):</b> el comprobante NUNCA llegó a que el SRI opinara
	 * sobre su CONTENIDO -- el XML firmado en disco no se puso a prueba (o la recepción quedó
	 * en duda por un corte de transporte). Regenerarlo cambiaría el contenido, y por tanto la
	 * firma, sin que nadie lo pida. Se REUSA tal cual está en {@code PathRetencionV2}
	 * alterno=3.</li>
	 * <li><b>6 (no autorizada):</b> el SRI YA opinó sobre el contenido y lo rechazó (ej. caso
	 * real, retención 216: {@code identificador 69 -- ERROR EN LA IDENTIFICACION DEL RECEPTOR},
	 * porque el XML llevaba cédula con un RUC de 13 dígitos). Ese XML tiene el defecto adentro:
	 * reenviarlo tal cual es garantía de que lo rechacen igual. Se REGENERA y se RE-FIRMA --
	 * pasando de nuevo por {@code generarXMLContentRetencionV2}, que ya aplica la validación
	 * del ítem 13 ({@code resolverTipoIdentificacionSujetoRetenido}): si el defecto que causó
	 * el rechazo ya se corrigió (como en la 216, donde el ítem 13 hace que ahora resuelva "04"
	 * en vez de "05"), el reenvío sale bien solo, sin tocar un dato a mano. Si el defecto NO se
	 * corrigió, la misma validación vuelve a lanzar y no se emite.</li>
	 * </ul>
	 * La clave de acceso no cambia en ningún caso (sale de la fecha de emisión y el
	 * secuencial, que no se tocan), así que regenerar en la rama del 6 no quema ningún
	 * secuencial nuevo.
	 */
	@Override
	public java.util.Map<String, Object> reenviarRetencionV2AlSri(Long idRetencion) throws Throwable {
		System.out.println("=== reenviarRetencionV2AlSri | idRetencion=" + idRetencion + " ===");

		// selectById usa getSingleResult(): si no existe, lanza NoResultException -- NUNCA
		// devuelve null (CLAUDE.md, EntityDaoImpl.selectById). El 404 lo arma quien llama esto
		// (RetencionV2Rest) capturando ese tipo de excepción, no un chequeo de null acá.
		RetencionV2 retencion = retencionV2DaoService.selectById(idRetencion, NombreEntidadesCobro.RETENCION_V2);

		// Guarda de estado (§3 del contrato). "estado" acá NO es el flag genérico -- es el
		// flujo de emisión electrónica (mismo patrón que CriterioVentaVigente, com.saa.ejb.sri,
		// commit 282c3361). Sólo se reenvían los tres estados que este mismo método escribe en
		// el flujo normal: 3 (firmada), 4 (enviada), 6 (no autorizada, rechazada por el SRI).
		Long estado = retencion.getEstado();
		if (estado == null || estado.longValue() == 1L) {
			throw new IncomeException("La retención V2 " + idRetencion + " nunca fue firmada (estado="
					+ estado + "). No se puede reenviar: use el proceso de emisión completa "
					+ "(POST /rtv2/procesarCompleta).");
		}
		if (estado.longValue() == 5L) {
			throw new IncomeException("La retención V2 " + idRetencion + " ya está autorizada (Aut. "
					+ nvl(retencion.getAutorizacion(), "") + "). No se reenvía.");
		}
		if (estado.longValue() != 3L && estado.longValue() != 4L && estado.longValue() != 6L) {
			throw new IncomeException("La retención V2 " + idRetencion + " está en un estado (" + estado
					+ ") que este reenvío no reconoce. No se reenvía.");
		}

		// idFacturador, ambiente y clave SIEMPRE de la propia retención -- este endpoint no
		// recibe body. El ambiente sale del facturador en base (línea ~131), igual que en
		// saveSingle -- NO el 1L hardcodeado de RetencionV2Rest:161, que es otro defecto.
		if (retencion.getFacturador() == null || retencion.getFacturador().getId() == null) {
			throw new IncomeException("La retención V2 " + idRetencion + " no tiene facturador asociado.");
		}
		Long idFacturador = retencion.getFacturador().getId();
		com.saa.model.cxc.Facturador facturadorDB = em.find(com.saa.model.cxc.Facturador.class, idFacturador);
		Long ambiente;
		if (facturadorDB != null && facturadorDB.getAmbiente() != null) {
			ambiente = facturadorDB.getAmbiente();
		} else {
			ambiente = retencion.getAmbiente() != null ? retencion.getAmbiente() : 1L;
		}
		String clave = retencion.getClave();
		if (clave == null || clave.trim().isEmpty()) {
			throw new IncomeException("La retención V2 " + idRetencion + " no tiene clave de acceso.");
		}

		String xmlFirmado;
		if (estado.longValue() == 6L) {
			// ÍTEM 15: el SRI ya rechazó el CONTENIDO de esta retención -- reenviar el mismo
			// XML es garantía de que lo rechacen igual. Se regenera y se re-firma, lo que pasa
			// de nuevo por la validación del ítem 13 (generarXMLRetencionV2 ->
			// generarXMLContentRetencionV2 -> resolverTipoIdentificacionSujetoRetenido): si el
			// tipo de identificación sigue sin poder resolverse o sin concordar con la
			// longitud, esto lanza IncomeException y NO se emite -- no se saltea la validación
			// por ser un reenvío. Mismo patrón que procesarRetencionV2Completa PASO 2/3.
			try {
				String[] resultadoXML = self().generarXMLRetencionV2(clave, ambiente);
				String xmlSinFirmar = new String(
						Files.readAllBytes(Paths.get(resultadoXML[2])), java.nio.charset.StandardCharsets.UTF_8);
				xmlFirmado = signatureService.firmarXMLFacturador(xmlSinFirmar, idFacturador);
			} catch (IncomeException e) {
				throw e;
			} catch (Throwable e) {
				throw new IncomeException("No se pudo regenerar o re-firmar el XML de la retención V2 "
						+ idRetencion + " (estado NO AUTORIZADO) para reenviarla: " + e.getMessage());
			}
		} else {
			// Estados 3 (firmada) y 4 (enviada): el contenido nunca se puso a prueba ante el
			// SRI. Se REUSA el XML firmado tal cual está en disco (alterno=3) -- NUNCA se
			// regenera ni se re-firma acá: regenerar cambiaría el contenido, y por tanto la
			// firma, sin que nadie lo pida, sobre un documento que el SRI todavía no evaluó.
			PathRetencionV2 pathFirmado = pathRetencionV2DaoService.selectUltimoFirmadoByRetencion(idRetencion);
			if (pathFirmado == null) {
				throw new IncomeException("La retención V2 " + idRetencion + " no tiene un XML firmado "
						+ "registrado (PathRetencionV2 alterno=3). No se puede reenviar sin re-firmar, y "
						+ "este endpoint no re-firma un documento en estado " + estado + ".");
			}
			String rutaAbsoluta = getBaseUploadDirectory() + pathFirmado.getPath();
			byte[] bytesXml;
			try {
				bytesXml = Files.readAllBytes(Paths.get(rutaAbsoluta));
			} catch (java.io.IOException e) {
				throw new IncomeException("La retención V2 " + idRetencion + " tiene registrado el XML "
						+ "firmado en '" + pathFirmado.getPath() + "' pero el archivo no está en disco ("
						+ rutaAbsoluta + "): " + e.getMessage() + ". No se puede reenviar sin re-firmar.");
			}
			xmlFirmado = new String(bytesXml, java.nio.charset.StandardCharsets.UTF_8);
		}

		// self(): autorizarRetencionV2 está anotado REQUIRES_NEW -- una llamada directa
		// (this.autorizarRetencionV2(...)) se saltaría los interceptores del contenedor y
		// correría en la transacción de este método. Mismo mecanismo que ya usa
		// procesarRetencionV2Completa (ver el comentario de self(), unas líneas más arriba).
		// En la rama del 6, autorizarRetencionV2 vuelve a escribir el XML en disco e inserta
		// una fila NUEVA de PathRetencionV2 alterno=3 (su paso 1-2, sin condición) -- el
		// rastro del XML regenerado queda solo, sin que este método tenga que insertarlo.
		java.util.Map<String, Object> resultadoAutorizacion = self().autorizarRetencionV2(
				idFacturador, ambiente, 1L /* conectaSRI */, clave, idRetencion, xmlFirmado, null, null);
		String mensaje = (String) resultadoAutorizacion.get("mensaje");

		// El resultado real (exito, estado, autorizacion) se lee de la retención YA
		// ACTUALIZADA por autorizarRetencionV2 en su propia transacción -- no se infiere del
		// texto de "mensaje", que es sólo para mostrarle al usuario.
		RetencionV2 retencionActualizada = retencionV2DaoService.selectById(idRetencion, NombreEntidadesCobro.RETENCION_V2);
		Long estadoFinal = retencionActualizada.getEstado();
		boolean exito = (estadoFinal != null) && (estadoFinal.longValue() == 5L);

		java.util.Map<String, Object> resultado = new java.util.HashMap<>();
		resultado.put("exito", exito);
		resultado.put("estado", estadoFinal);
		resultado.put("mensaje", mensaje);
		resultado.put("clave", clave);
		if (exito) {
			resultado.put("autorizacion", retencionActualizada.getAutorizacion());

			// ÍTEM 21 (2026-09-10), corrección del propio contrato del ítem 12/15. El §2.2
			// original decía "no vuelve a generar contabilidad ni a aplicar el pago: eso ya se
			// hizo cuando se emitió" -- FALSO en todos los casos que este método atiende.
			// procesarRetencionV2Completa hace PASO 5 (asiento) y PASO 5.1 (cruce) DESPUÉS de
			// autorizar y retorna temprano si el SRI no autoriza en el primer intento -- si
			// autoriza recién en un reenvío (estados 3, 4 o 6, que es exactamente lo que este
			// método atiende), esos dos pasos NUNCA corrieron. Sin esto, toda retención
			// reenviada quedaba autorizada pero sin afectar el saldo de la factura.
			cerrarContabilidadYCruceRetencionV2(idRetencion, resultado);
		}
		return resultado;
	}

	/**
	 * PASO 5 + 5.1 del flujo de emisión de una retención V2 ya AUTORIZADA por el SRI: genera el
	 * asiento contable y, si aplicó, registra el cruce con la factura de compra. Compartido por
	 * {@code procesarRetencionV2Completa} (camino de emisión normal) y
	 * {@code reenviarRetencionV2AlSri} (ítem 21, 2026-09-10) -- el SRI puede autorizar en el
	 * primer intento o recién en un reenvío posterior, y en los dos casos hace falta cerrar el
	 * mismo ciclo.
	 * <p>
	 * La retención ya está autorizada cuando esto corre: es irreversible ante el SRI, así que
	 * <b>ningún error de acá tumba al llamador</b> -- se captura, se deja constancia en
	 * {@code resultado} y se sigue. Muta {@code resultado} in situ (no hay valor de retorno)
	 * para que los dos llamadores usen las mismas claves de siempre: {@code asiento},
	 * {@code contabilidadPendiente}, {@code advertenciaAsiento}, {@code aplicacionPago},
	 * {@code cruceFacturaPendiente}, {@code advertenciaAplicacion} -- así el que consuma la
	 * respuesta (frontend o el propio usuario mirando el JSON) sabe explícitamente si el
	 * asiento y el cruce quedaron hechos, sin tener que ir a mirar la factura a mano.
	 */
	private void cerrarContabilidadYCruceRetencionV2(Long idRetencion, java.util.Map<String, Object> resultado) {
		boolean asientoOk = false;
		System.out.println("Generando asiento contable de Retención V2 " + idRetencion + "...");
		try {
			java.util.Map<String, Object> resAsiento = self().generarContabilidadRetencionV2(idRetencion);
			if (Boolean.TRUE.equals(resAsiento.get("aplica"))) {
				asientoOk = true;
				resultado.put("asiento", resAsiento.get("numeroAlterno"));
				resultado.put("idAsiento", resAsiento.get("idAsiento"));
			}
		} catch (Throwable e) {
			resultado.put("contabilidadPendiente", true);
			resultado.put("advertenciaAsiento",
					"Retención V2 autorizada pero ocurrió un error al generar el asiento contable: "
					+ e.getMessage()
					+ ". Genere el asiento desde Contabilidad o vuelva a consultar el estado de la retención.");
			System.err.println("⚠ Error en asiento contable de Retención V2: " + e.getMessage());
			e.printStackTrace();
		}

		if (asientoOk) {
			System.out.println("Registrando el cruce con la factura de compra de la Retención V2 "
					+ idRetencion + "...");
			try {
				java.util.Map<String, Object> resAplicacion = self().aplicarPagoRetencionV2(idRetencion);
				resultado.put("aplicacionPago", resAplicacion.get("idAplicacion"));
				// Retención de total 0,00: no lanza excepción (ver aplicarPagoRetencionV2), así
				// que este try no falla — pero tampoco hay cruce real. Se propaga la marca para
				// que el llamador no la confunda con "ya estaba completo" ni con "pendiente".
				if (Boolean.TRUE.equals(resAplicacion.get("sinMontoACruzar"))) {
					resultado.put("sinMontoACruzar", true);
				}
			} catch (Throwable e) {
				resultado.put("cruceFacturaPendiente", true);
				resultado.put("advertenciaAplicacion",
						"Retención V2 autorizada y contabilizada, pero no se pudo registrar el cruce "
						+ "con la factura de compra: " + e.getMessage()
						+ ". El cruce queda PENDIENTE: corrija el problema y vuelva a consultar el "
						+ "estado de la retención para completarlo.");
				System.err.println("⚠ Error al registrar el cruce con la factura: " + e.getMessage());
				e.printStackTrace();
			}
		}
	}

	/**
	 * ÍTEM 26, encargo 2026-09-10. Contabiliza (asiento + cruce) una retención V2 YA
	 * AUTORIZADA a la que no se le completó el cierre. No escribe lógica nueva: reusa
	 * {@code cerrarContabilidadYCruceRetencionV2}. Si el asiento no se pudo generar, agrega
	 * {@code erroresContables} con el detalle que ya produce {@code validarCuentasContablesRetencion}
	 * -- mismo validador que usa el PASO 0 de la emisión, para no obligar al usuario a adivinar
	 * qué cuenta falta.
	 */
	@Override
	public java.util.Map<String, Object> contabilizarRetencionV2(Long idRetencion) throws Throwable {
		System.out.println("=== contabilizarRetencionV2 | idRetencion=" + idRetencion + " ===");

		// selectById lanza NoResultException si no existe -- nunca null (ver ítem 12).
		RetencionV2 retencion = retencionV2DaoService.selectById(idRetencion, NombreEntidadesCobro.RETENCION_V2);

		Long estado = retencion.getEstado();
		if (estado == null || estado.longValue() != 5L) {
			throw new IncomeException("La retención V2 " + idRetencion + " no está autorizada (estado="
					+ estado + "). Sólo se puede contabilizar un documento autorizado.");
		}

		boolean teniaAsientoAntes = (retencion.getAsiento() != null);
		List<com.saa.model.cxp.AplicacionPagoCxp> aplicacionesAntes =
				aplicacionPagoCxpDaoService.selectActivasByDocumento("RETENCION_V2", idRetencion);
		boolean teniaCruceAntes = aplicacionesAntes != null && !aplicacionesAntes.isEmpty();

		java.util.Map<String, Object> resultado = new java.util.HashMap<>();
		cerrarContabilidadYCruceRetencionV2(idRetencion, resultado);

		if (Boolean.TRUE.equals(resultado.get("contabilidadPendiente"))) {
			agregarErroresContablesRetencionV2(retencion, resultado);
		}

		// Retención de total 0,00: nunca va a tener cruce (aplicarPagoRetencionV2 no lo
		// intenta), así que "teniaCruceAntes" queda en false para siempre y no puede ser
		// la vara de si está completa — se usa "sinMontoACruzar" en su lugar.
		// docs/logica-negocio/cxc/PLAN-RETENCION-SOBRE-NOTA-DE-VENTA.md §6.1 (BE-9).
		boolean sinMontoACruzar = Boolean.TRUE.equals(resultado.get("sinMontoACruzar"));

		boolean exito = !Boolean.TRUE.equals(resultado.get("contabilidadPendiente"))
				&& !Boolean.TRUE.equals(resultado.get("cruceFacturaPendiente"));
		boolean yaEstabaCompleto = teniaAsientoAntes && (teniaCruceAntes || sinMontoACruzar);

		resultado.put("exito", exito);
		resultado.put("yaEstabaCompleto", yaEstabaCompleto);
		if (exito) {
			if (sinMontoACruzar) {
				resultado.put("mensaje", yaEstabaCompleto
						? "La retención ya tenía asiento. Es de total $0,00: no hay cruce que registrar."
						: "Asiento registrado. La retención es de total $0,00: no hay cruce que registrar.");
			} else {
				resultado.put("mensaje", yaEstabaCompleto
						? "La retención ya tenía asiento y cruce."
						: "Asiento y cruce registrados.");
			}
		} else if (Boolean.TRUE.equals(resultado.get("contabilidadPendiente"))) {
			resultado.put("mensaje", nvl((String) resultado.get("advertenciaAsiento"),
					"No se pudo generar el asiento contable."));
		} else {
			resultado.put("mensaje", nvl((String) resultado.get("advertenciaAplicacion"),
					"El asiento se generó, pero no se pudo registrar el cruce con la factura."));
		}
		return resultado;
	}

	/**
	 * Arma {@code erroresContables} igual que el PASO 0 de la emisión: convierte los detalles
	 * V2 a {@code DetalleRetencion} (V1) para reusar {@code validarCuentasContablesRetencion}
	 * sin duplicar la lógica de validación. Si esto mismo falla, no tumba la respuesta del
	 * botón -- sólo se queda sin la lista detallada.
	 */
	private void agregarErroresContablesRetencionV2(RetencionV2 retencion, java.util.Map<String, Object> resultado) {
		try {
			if (retencion.getFacturador() == null || retencion.getFacturador().getEmpresa() == null) {
				return;
			}
			Long idEmpresa = retencion.getFacturador().getEmpresa().getCodigo();
			@SuppressWarnings("unchecked")
			List<DetalleRetencionV2> detalles = em.createQuery(
					"select d from DetalleRetencionV2 d where d.retencionV2.id = :id")
					.setParameter("id", retencion.getId()).getResultList();
			java.util.List<com.saa.model.cxc.DetalleRetencion> detallesParaValidar = new java.util.ArrayList<>();
			for (DetalleRetencionV2 d : detalles) {
				com.saa.model.cxc.DetalleRetencion dr = new com.saa.model.cxc.DetalleRetencion();
				dr.setCodImpuesto(d.getCodImpuesto());
				dr.setCodRetencion(d.getCodRetencion());
				dr.setValorReten(d.getValorReten());
				detallesParaValidar.add(dr);
			}
			com.saa.model.cxc.Retencion retencionDummy = new com.saa.model.cxc.Retencion();
			retencionDummy.setProveedor(retencion.getProveedor());
			java.util.List<String> erroresContables = asientoContableService.validarCuentasContablesRetencion(
					retencionDummy, detallesParaValidar, idEmpresa);
			resultado.put("erroresContables", erroresContables);
		} catch (Throwable e) {
			System.err.println("⚠ No se pudo detallar erroresContables de la retención V2 "
					+ retencion.getId() + ": " + e.getMessage());
		}
	}

	private String llamarRecepcionSRI(String url, byte[] xmlBytes, PrintWriter log) throws Exception {
		try {
			String xmlBase64 = java.util.Base64.getEncoder().encodeToString(xmlBytes);
			String soapEnvelope =
				"<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\" " +
				"xmlns:rec=\"http://ec.gob.sri.ws.recepcion\">" +
				"<soapenv:Header/><soapenv:Body>" +
				"<rec:validarComprobante><xml>" + xmlBase64 + "</xml></rec:validarComprobante>" +
				"</soapenv:Body></soapenv:Envelope>";

			String respuestaCompleta = com.saa.ejb.cxc.util.SriHttpUtil.enviarSoap(url, soapEnvelope);
			System.out.println(">>> RESPUESTA COMPLETA WS1 SRI (RTV2):\n" + respuestaCompleta);
			log.println("Respuesta WS1 completa: " + respuestaCompleta);

			javax.xml.parsers.DocumentBuilderFactory dbf = javax.xml.parsers.DocumentBuilderFactory.newInstance();
			dbf.setNamespaceAware(true);
			org.w3c.dom.Element docEl = dbf.newDocumentBuilder()
					.parse(new java.io.ByteArrayInputStream(respuestaCompleta.getBytes("UTF-8")))
					.getDocumentElement();

			NodeList estadoList = docEl.getElementsByTagNameNS("*", "estado");
			if (estadoList.getLength() == 0) estadoList = docEl.getElementsByTagName("estado");
			if (estadoList.getLength() > 0) {
				String estado = estadoList.item(0).getTextContent();
				System.out.println(">>> Estado WS1 extraído: [" + estado + "]");

				NodeList mensajeList = docEl.getElementsByTagNameNS("*", "mensaje");
				if (mensajeList.getLength() == 0) mensajeList = docEl.getElementsByTagName("mensaje");
				if (mensajeList.getLength() > 0) {
					String mensaje = mensajeList.item(0).getTextContent();
					if (mensaje != null && mensaje.contains("CLAVE ACCESO REGISTRADA")) {
						return "CLAVE ACCESO REGISTRADA";
					}
				}

				if ("DEVUELTA".equals(estado)) {
					StringBuilder sbErrores = new StringBuilder("DEVUELTA");
					NodeList mensajesDevuelta = docEl.getElementsByTagNameNS("*", "mensajeDevuelta");
					if (mensajesDevuelta.getLength() == 0) mensajesDevuelta = docEl.getElementsByTagName("mensajeDevuelta");
					System.err.println(">>> SRI rechazó la RTV2 (DEVUELTA). Errores: " + mensajesDevuelta.getLength());
					log.println(">>> Errores DEVUELTA: " + mensajesDevuelta.getLength());
					for (int i = 0; i < mensajesDevuelta.getLength(); i++) {
						org.w3c.dom.Node nodeMD = mensajesDevuelta.item(i);
						String identificador = extraerTextoHijo(nodeMD, "identificador");
						String msgError      = extraerTextoHijo(nodeMD, "mensaje");
						String infoAd        = extraerTextoHijo(nodeMD, "informacionAdicional");
						String tipo          = extraerTextoHijo(nodeMD, "tipo");
						String lineaError = " | [" + tipo + "] Id:" + identificador + " Msg:" + msgError + " Info:" + infoAd;
						sbErrores.append(lineaError);
						System.err.println("  ERROR SRI[" + i + "]: tipo=" + tipo + " | identificador=" + identificador + " | mensaje=" + msgError + " | informacionAdicional=" + infoAd);
						log.println("  ERROR SRI[" + i + "]: " + lineaError);
					}
					return sbErrores.toString();
				}
				return estado;
			}
			// ÍTEM 12 (2026-09-09): si no hay <estado>, puede ser un FAULT de la propia
			// infraestructura del SRI (soap:Server / faultstring), no del comprobante --
			// pasó el 2026-09-09 con "GenericJDBCException: Could not open connection". Antes
			// esto se perdía como "SIN_RESPUESTA" y la causa real quedaba enterrada SOLO en
			// el .txt de disco, mientras la pantalla mostraba una consecuencia ("No existen
			// datos para los parámetros ingresados") sin ninguna pista de la causa real. Se
			// propaga el faultstring si existe, para que el mensaje de reenvío lo muestre.
			NodeList faultStringList = docEl.getElementsByTagNameNS("*", "faultstring");
			if (faultStringList.getLength() == 0) faultStringList = docEl.getElementsByTagName("faultstring");
			if (faultStringList.getLength() > 0) {
				String faultstring = faultStringList.item(0).getTextContent();
				System.err.println(">>> FAULT del servidor SRI (WS1/recepcion): " + faultstring);
				log.println(">>> FAULT del servidor SRI (WS1/recepcion): " + faultstring);
				return "FALLO_INFRAESTRUCTURA_SRI: " + faultstring;
			}
			System.err.println(">>> ADVERTENCIA: No se encontró <estado> en la respuesta WS1 (RTV2)");
			return "SIN_RESPUESTA";
		} catch (Exception e) {
			System.err.println(">>> ERROR en llamarRecepcionSRI RTV2: " + e.getMessage());
			log.println("Error en llamarRecepcionSRI: " + e.getMessage());
			e.printStackTrace(log);
			throw e;
		}
	}

	private String extraerTextoHijo(org.w3c.dom.Node nodo, String nombreHijo) {
		if (nodo == null) return "";
		NodeList hijos = nodo.getChildNodes();
		for (int i = 0; i < hijos.getLength(); i++) {
			org.w3c.dom.Node hijo = hijos.item(i);
			if (nombreHijo.equals(hijo.getLocalName()) || nombreHijo.equals(hijo.getNodeName())) {
				return hijo.getTextContent() != null ? hijo.getTextContent().trim() : "";
			}
		}
		return "";
	}
	
	/**
	 * Lote 12 (VCN #8): WS2 con hasta 3 reintentos (2, 4 y 8 s) mientras el SRI conteste algo intermedio (sin autorizacion todavia). Un AUTORIZADO o
	 * un NO AUTORIZADO expreso cortan los reintentos.
	 */
	private ResultadoAutorizacion llamarAutorizacionConReintentos(String url, String claveAcceso) throws Exception {
		ResultadoAutorizacion ra = llamarAutorizacionSRI(url, claveAcceso);
		long[] esperas = { 2000L, 4000L, 8000L };
		for (int i = 0; i < esperas.length && com.saa.ejb.cxc.util.EstadoSri.esPendiente(ra.estado); i++) {
			System.out.println(">>> WS2 sin autorizacion todavia (estado [" + ra.estado + "]); reintento " + (i + 1) + " en " + esperas[i] + " ms");
			try { Thread.sleep(esperas[i]); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); break; }
			ra = llamarAutorizacionSRI(url, claveAcceso);
		}
		return ra;
	}

	private ResultadoAutorizacion llamarAutorizacionSRI(String url, String claveAcceso) throws Exception {
		try {
			String soapEnvelope =
				"<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\" " +
				"xmlns:aut=\"http://ec.gob.sri.ws.autorizacion\">" +
				"<soapenv:Header/><soapenv:Body>" +
				"<aut:autorizacionComprobante><claveAccesoComprobante>" + claveAcceso + "</claveAccesoComprobante>" +
				"</aut:autorizacionComprobante></soapenv:Body></soapenv:Envelope>";

			String respuestaCompleta = com.saa.ejb.cxc.util.SriHttpUtil.enviarSoap(url, soapEnvelope);
			System.out.println(">>> XML RESPUESTA WS2 (Autorización SRI - RTV2):\n" + respuestaCompleta);

			ResultadoAutorizacion resultado = new ResultadoAutorizacion();
			resultado.respuestaCompleta = respuestaCompleta;

			javax.xml.parsers.DocumentBuilderFactory dbf = javax.xml.parsers.DocumentBuilderFactory.newInstance();
			dbf.setNamespaceAware(true);
			org.w3c.dom.Element docEl = dbf.newDocumentBuilder()
					.parse(new java.io.ByteArrayInputStream(respuestaCompleta.getBytes("UTF-8")))
					.getDocumentElement();

			NodeList estadoList = docEl.getElementsByTagNameNS("*", "estado");
			if (estadoList.getLength() == 0) estadoList = docEl.getElementsByTagName("estado");
			if (estadoList.getLength() > 0) {
				resultado.estado = estadoList.item(0).getTextContent();
				System.out.println(">>> Estado WS2: " + resultado.estado);
			} else {
				// ÍTEM 12 (2026-09-09): mismo caso que en llamarRecepcionSRI -- sin <estado>
				// puede ser un FAULT de infraestructura del SRI, no un rechazo del comprobante.
				// Se deja constancia en resultado.mensaje para que autorizarRetencionV2 la
				// arme en el mensaje final en vez de mostrar "Estado: null".
				NodeList faultStringList = docEl.getElementsByTagNameNS("*", "faultstring");
				if (faultStringList.getLength() == 0) faultStringList = docEl.getElementsByTagName("faultstring");
				if (faultStringList.getLength() > 0) {
					String faultstring = faultStringList.item(0).getTextContent();
					System.err.println(">>> FAULT del servidor SRI (WS2/autorizacion): " + faultstring);
					resultado.estado = "FALLO_INFRAESTRUCTURA_SRI";
					resultado.mensaje = faultstring;
				} else {
					System.err.println(">>> ADVERTENCIA: No se encontró <estado> en respuesta WS2 (RTV2)");
				}
			}

			NodeList numAutList = docEl.getElementsByTagNameNS("*", "numeroAutorizacion");
			if (numAutList.getLength() > 0) resultado.numeroAutorizacion = numAutList.item(0).getTextContent();

			NodeList fechaAutList = docEl.getElementsByTagNameNS("*", "fechaAutorizacion");
			if (fechaAutList.getLength() > 0) resultado.fechaAutorizacion = fechaAutList.item(0).getTextContent();

			NodeList comprobanteList = docEl.getElementsByTagNameNS("*", "comprobante");
			if (comprobanteList.getLength() > 0) resultado.comprobanteXML = comprobanteList.item(0).getTextContent();

			NodeList mensajeIdList = docEl.getElementsByTagNameNS("*", "identificador");
			if (mensajeIdList.getLength() > 0) resultado.mensajeId = mensajeIdList.item(0).getTextContent();

			NodeList mensajeList = docEl.getElementsByTagNameNS("*", "mensaje");
			if (mensajeList.getLength() > 0) resultado.mensaje = mensajeList.item(0).getTextContent();

			NodeList infoAdicionalList = docEl.getElementsByTagNameNS("*", "informacionAdicional");
			if (infoAdicionalList.getLength() > 0) resultado.informacionAdicional = infoAdicionalList.item(0).getTextContent();

			return resultado;
		} catch (Exception e) {
			System.err.println(">>> ERROR en llamarAutorizacionSRI RTV2: " + e.getMessage());
			e.printStackTrace();
			throw e;
		}
	}
	
	private LocalDateTime parseFechaAutorizacion(String fechaStr) {
		try {
			DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
			return LocalDateTime.parse(fechaStr, formatter);
		} catch (Exception e) {
			return LocalDateTime.now();
		}
	}
	
	private static class ResultadoAutorizacion {
		String estado;
		String numeroAutorizacion;
		String fechaAutorizacion;
		String comprobanteXML;
		String mensajeId;
		String mensaje;
		String informacionAdicional;
		String respuestaCompleta;
	}

	@Override
	public java.util.Map<String, Object> reenviarEmail(Long idRetencion, String destinatarios) throws Throwable {
		System.out.println("=== reenviarEmail RTV2 | id=" + idRetencion + " | destinatarios=" + destinatarios + " ===");
		java.util.Map<String, Object> resultado = new java.util.HashMap<>();
		resultado.put("exito", false);

		if (destinatarios == null || destinatarios.trim().isEmpty()) {
			resultado.put("mensaje", "Debe especificar al menos un correo electrónico destinatario.");
			return resultado;
		}

		RetencionV2 retencion = retencionV2DaoService.selectById(idRetencion, com.saa.model.cxc.NombreEntidadesCobro.RETENCION_V2);
		if (retencion == null) {
			resultado.put("mensaje", "No se encontró la retención V2 con ID: " + idRetencion);
			return resultado;
		}
		if (!Long.valueOf(5L).equals(retencion.getEstado())) {
			resultado.put("mensaje", "Solo se puede reenviar el email de retenciones autorizadas. Estado actual: " + retencion.getEstado());
			return resultado;
		}

		String clave       = retencion.getClave();
		Long idFacturador  = retencion.getFacturador().getId();
		String resourcesPath = getBaseUploadDirectory() + "resources/" + idFacturador;

		// Leer XML autorizado
		String xmlAutorizado = null;
		try {
			java.nio.file.Path pXml = java.nio.file.Paths.get(resourcesPath + "/rtv2/a/" + clave + ".xml");
			if (java.nio.file.Files.exists(pXml))
				xmlAutorizado = new String(java.nio.file.Files.readAllBytes(pXml), "UTF-8");
		} catch (Exception e) { System.err.println("⚠ Error leyendo XML RTV2: " + e.getMessage()); }

		// Leer PDF, o regenerarlo si no existe (cubre documentos anteriores al fix)
		byte[] pdfBytes = null;
		try {
			java.nio.file.Path pPdf = java.nio.file.Paths.get(resourcesPath + "/rtv2/a/" + clave + ".pdf");
			if (java.nio.file.Files.exists(pPdf)) {
				pdfBytes = java.nio.file.Files.readAllBytes(pPdf);
				System.out.println("✓ PDF RTV2 leído desde disco.");
			} else {
				System.out.println("ℹ PDF RTV2 no encontrado en disco. Regenerando...");
				try {
					java.util.Map<String, Object> pdfParams = new java.util.HashMap<>();
					pdfParams.put("P_ID_RETENCION_V2", retencion.getId());
					pdfBytes = reporteService.generarReporte("cxc", "RPRT_RIDE_RETENCION_V2", pdfParams, "PDF");
					if (pdfBytes != null && pdfBytes.length > 0) {
						java.nio.file.Files.createDirectories(pPdf.getParent());
						java.nio.file.Files.write(pPdf, pdfBytes);
						System.out.println("✓ PDF RTV2 regenerado y guardado en disco.");
					}
				} catch (Exception pdfEx) {
					System.err.println("⚠ No se pudo regenerar el PDF RTV2: " + pdfEx.getMessage());
				}
			}
		} catch (Exception e) { System.err.println("⚠ Error leyendo/regenerando PDF RTV2: " + e.getMessage()); }

		String razonSocial = retencion.getFacturador() != null
				? nvl(retencion.getFacturador().getRazonSocial(), nvl(retencion.getFacturador().getNombre(), "")) : "";
		String numeroDoc = nvl(retencion.getNumero(), clave);

		String[] lista = destinatarios.split(";");
		java.util.List<String> enviados = new java.util.ArrayList<>();
		java.util.List<String> fallidos = new java.util.ArrayList<>();
		for (String mail : lista) {
			String m = mail.trim();
			if (m.isEmpty()) continue;
			try {
				emailFacturaService.enviarFacturaAutorizada(m, numeroDoc, clave, razonSocial, "Retención", xmlAutorizado, pdfBytes);
				enviados.add(m);
			} catch (Exception e) { fallidos.add(m + " (" + e.getMessage() + ")"); }
		}

		resultado.put("emailsEnviados", enviados);
		resultado.put("emailsFallidos", fallidos);
		resultado.put("clave", clave);
		if (!enviados.isEmpty()) {
			resultado.put("exito", true);
			resultado.put("mensaje", "Email enviado a " + enviados.size() + " destinatario(s).");
		} else {
			resultado.put("mensaje", "No se pudo enviar el email a ningún destinatario.");
		}
		return resultado;
	}

	/**
	 * Orquesta el proceso completo SIN transacción propia (NOT_SUPPORTED): cada
	 * etapa se confirma por separado a través de {@link #self()}.
	 * <p>
	 * Regla de negocio que impone este diseño: el envío al SRI es irreversible,
	 * así que un fallo tardío (asiento contable o cruce con la factura de
	 * compra) NUNCA debe reversar la retención ya autorizada.
	 * <ul>
	 *   <li>Si falla antes de enviar al SRI → la retención se elimina (no existió).</li>
	 *   <li>Si el SRI la recibe → la retención QUEDA grabada pase lo que pase.</li>
	 *   <li>Si el SRI la autoriza → se genera la contabilidad en transacción aparte.</li>
	 *   <li>Si falla el cruce con la factura → sólo ese cruce queda pendiente.</li>
	 * </ul>
	 */
	@Override
	@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
	public java.util.Map<String, Object> procesarRetencionV2Completa(RetencionV2 retencion,
			java.util.List<DetalleRetencionV2> detalles,
			Long ambiente, Long conectaSRI, String destinatario, String pathLogo) throws Throwable {

		System.out.println("=== INICIANDO PROCESO COMPLETO DE RETENCIÓN V2 ===");
		// U-3: lo primero, el usuario del documento existe; sin usuario válido no se emite ni se contabiliza nada.
		usuarioValidacionService.validar(retencion.getUsuario());
		java.util.Map<String, Object> resultado = new java.util.HashMap<>();
		resultado.put("exito", false);

		// Lote 12 (VCN #7): las lineas de renta se validan contra la tarifa activa; el valor lo fija el servidor si difiere hasta un centavo.
		if (detalles != null) {
			java.util.List<com.saa.ejb.cxc.service.TarifaRetencionService.Linea> lineasTarifa = new java.util.ArrayList<>();
			int nLinea = 0;
			for (DetalleRetencionV2 d : detalles) {
				lineasTarifa.add(new com.saa.ejb.cxc.service.TarifaRetencionService.Linea(d.getCodImpuesto(), d.getCodRetencion(),
						d.getBaseImponible(), d.getPorcentajeReten(), d.getValorReten(), "Linea " + (++nLinea)));
			}
			try {
				java.util.List<Double> valoresTarifa = tarifaRetencionService.validarRenta(lineasTarifa);
				int iv = 0;
				for (DetalleRetencionV2 d : detalles) {
					d.setValorReten(valoresTarifa.get(iv++));
				}
			} catch (IncomeException ex) {
				resultado.put("etapa", "VALIDACION_RETENCION");
				resultado.put("mensaje", ex.getMessage());
				return resultado;
			}
		}

		// ── PASO 0: Validar configuración contable ANTES de grabar ─────────────
		if (retencion.getFacturador() != null
				&& com.saa.ejb.cxc.util.GeneraConta.asienta(retencion.getFacturador())) {

			if (retencion.getFacturador().getEmpresa() == null) {
				resultado.put("etapa", "VALIDACION_CONTABLE");
				resultado.put("mensaje", "El facturador tiene habilitada la generación contable "
						+ "pero no tiene empresa contable configurada.");
				return resultado;
			}

			Long idEmpresa = retencion.getFacturador().getEmpresa().getCodigo();
			System.out.println("PASO 0: Validando cuentas contables para empresa " + idEmpresa + "...");

			// Convertir DetalleRetencionV2 → DetalleRetencion para reutilizar validador.
			// codImpuesto es obligatorio: sin él el validador no puede resolver la
			// categoría LSRI y buscaría la cuenta en el catálogo equivocado.
			java.util.List<com.saa.model.cxc.DetalleRetencion> detalesParaValidar = new java.util.ArrayList<>();
			if (detalles != null) {
				for (DetalleRetencionV2 d : detalles) {
					com.saa.model.cxc.DetalleRetencion dr = new com.saa.model.cxc.DetalleRetencion();
					dr.setCodImpuesto(d.getCodImpuesto());
					dr.setCodRetencion(d.getCodRetencion());
					dr.setValorReten(d.getValorReten());
					detalesParaValidar.add(dr);
				}
			}
			// Construir objeto Retencion "dummy" para reutilizar validarCuentasContablesRetencion
			com.saa.model.cxc.Retencion retencionDummy = new com.saa.model.cxc.Retencion();
			retencionDummy.setProveedor(retencion.getProveedor());

			java.util.List<String> erroresContables =
					asientoContableService.validarCuentasContablesRetencion(retencionDummy, detalesParaValidar, idEmpresa);

			if (!erroresContables.isEmpty()) {
				resultado.put("etapa", "VALIDACION_CONTABLE");
				resultado.put("mensaje", "No se puede emitir la retención V2: faltan cuentas contables.");
				resultado.put("erroresContables", erroresContables);
				StringBuilder sb = new StringBuilder("Faltan cuentas contables configuradas:\n");
				for (int i = 0; i < erroresContables.size(); i++)
					sb.append("  ").append(i + 1).append(". ").append(erroresContables.get(i)).append("\n");
				resultado.put("error", sb.toString());
				System.err.println("✗ Validación contable fallida:\n" + sb);
				return resultado;
			}
			System.out.println("✓ Validación contable OK.");
		}

		// ── PASO 0.1: La factura de compra a la que afecta debe existir ────────
		// El pago a la factura se registra junto con el asiento, así que sin
		// factura no se puede emitir la retención: se valida ANTES de firmar y
		// enviar al SRI, cuando todavía se puede abortar sin consecuencias.
		if (retencion.getFacturador() != null
				&& com.saa.ejb.cxc.util.GeneraConta.asienta(retencion.getFacturador())
				&& retencion.getFacturador().getEmpresa() != null) {
			try {
				Long idEmpresaValida = retencion.getFacturador().getEmpresa().getCodigo();
				Long idProveedorValida = (retencion.getProveedor() != null)
						? retencion.getProveedor().getCodigo() : null;
				// ÍTEM 17 (2026-09-15, AUDITORIA-ESTADO-CUENTA-TITULAR.md P2): se guarda el
				// tipoDocReten junto al número -- una retención sobre liquidación (03) se
				// resuelve contra PGS.LQCC, no contra FacturaCompra. Mismo resolutor que usa
				// el cruce real (AplicacionPagoCxpService.resolverDocumentoSustentoPorTipo),
				// para que PASO 0.1 y el cruce nunca discrepen.
				java.util.Map<String, String> documentos = new java.util.LinkedHashMap<>();
				if (detalles != null) {
					for (DetalleRetencionV2 detalle : detalles) {
						if (detalle.getNumDocReten() != null
								&& !detalle.getNumDocReten().trim().isEmpty()) {
							documentos.putIfAbsent(detalle.getNumDocReten().trim(), detalle.getTipoDocReten());
						}
					}
				}
				if (documentos.isEmpty()) {
					resultado.put("etapa", "VALIDACION_FACTURA");
					resultado.put("mensaje", "La retención no indica el número de la factura de compra "
							+ "a la que afecta (documento sustento).");
					return resultado;
				}
				for (java.util.Map.Entry<String, String> entrada : documentos.entrySet()) {
					aplicacionPagoCxpService.resolverDocumentoSustentoPorTipo(
							entrada.getValue(), entrada.getKey(), idProveedorValida, idEmpresaValida);
				}
				System.out.println("✓ Factura(s)/Liquidación(es) de compra afectada(s) verificada(s): "
						+ documentos);
			} catch (Throwable e) {
				resultado.put("etapa", "VALIDACION_FACTURA");
				resultado.put("mensaje", e.getMessage());
				resultado.put("error", e.getMessage());
				System.err.println("✗ Validación de factura afectada fallida: " + e.getMessage());
				return resultado;
			}
		}

		// ── PASO 0.2: numDocSustento debe tener 15 dígitos ─────────────────────
		// A diferencia del PASO 0.1, corre SIEMPRE — no sólo cuando el facturador genera
		// contabilidad. El SRI exige el patrón [0-9]{15} para numDocSustento; una nota de
		// venta manual con un segmento sin completar (p. ej. secuencial de 7 dígitos) lo
		// incumple. docs/.../PLAN-RETENCION-SOBRE-NOTA-DE-VENTA.md §6: la retención 278
		// volvió DEVUELTA del SRI por esto exactamente, sin que ninguna validación previa
		// la hubiera detectado.
		if (detalles != null) {
			for (DetalleRetencionV2 detalle : detalles) {
				String numDocReten = detalle.getNumDocReten();
				String normalizado = com.saa.ejb.cxc.util.NumeroDocumentoSri.normalizarA15(numDocReten);
				if (!normalizado.matches("[0-9]{15}")) {
					resultado.put("etapa", "VALIDACION_FACTURA");
					resultado.put("mensaje", "El número del documento sustento " + nvl(numDocReten, "")
							+ " debe tener 15 dígitos (EEE-PPP-SSSSSSSSS).");
					return resultado;
				}
			}
		}

		try {
			if (ambiente  == null) ambiente  = 1L;
			if (conectaSRI == null) conectaSRI = 1L;
			if (pathLogo  == null) pathLogo  = "resources/logos/logo_aso.png";

			// ── PASO 1: Grabar retención V2 y sus detalles ─────────────────────
			// Transacción propia: a partir de aquí la retención existe en BD
			// aunque cualquier paso posterior falle.
			System.out.println("PASO 1: Grabando retención V2 y detalles en base de datos...");
			try {
				retencion = self().grabarRetencionV2ConDetalles(retencion, detalles);
			} catch (Throwable e) {
				resultado.put("etapa", "GRABADO_RETENCION");
				resultado.put("mensaje", "Error al grabar la retención V2: " + e.getMessage());
				resultado.put("error", e.getMessage());
				return resultado;
			}
			resultado.put("retencion",   retencion);
			resultado.put("idRetencion", retencion.getId());
			System.out.println("✓ Retención V2 grabada ID: " + retencion.getId()
					+ " | Clave: " + retencion.getClave());

			if (destinatario == null && retencion.getProveedor() != null)
				destinatario = retencion.getProveedor().getEmail();

			final Long idRetencion = retencion.getId();

			String clave = retencion.getClave();
			if (clave == null || clave.isEmpty()) {
				self().eliminarRetencionV2NoEmitida(idRetencion);
				throw new Exception("La retención V2 no tiene clave de acceso");
			}
			Long idFacturador = retencion.getFacturador() != null ? retencion.getFacturador().getId() : null;
			if (idFacturador == null) {
				self().eliminarRetencionV2NoEmitida(idRetencion);
				throw new Exception("La retención V2 no tiene facturador asociado");
			}

			resultado.put("claveAcceso", clave);
			// Usar el ambiente del facturador (ya resuelto en saveSingle) — NO del frontend
			ambiente = retencion.getAmbiente();
			if (ambiente == null) ambiente = 1L;
			if (conectaSRI == null) conectaSRI = 1L;
			System.out.println(">>> AMBIENTE (desde facturador BD): " + ambiente
					+ (ambiente == 2L ? " (PRODUCCIÓN)" : " (PRUEBAS)") + " | CONECTA_SRI: " + conectaSRI);

			// ── PASO 2 y 3: Generar y firmar XML ──────────────────────────────
			String xmlFirmado;
			try {
				System.out.println("PASO 2: Generando XML de retención V2...");
				String[] resultadoXML = self().generarXMLRetencionV2(clave, ambiente);
				String xmlSinFirmar = new String(
						java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(resultadoXML[2])),
						java.nio.charset.StandardCharsets.UTF_8);
				System.out.println("PASO 3: Firmando XML...");
				xmlFirmado = signatureService.firmarXMLFacturador(xmlSinFirmar, idFacturador);
				System.out.println("✓ XML generado y firmado.");
			} catch (Throwable e) {
				// Nada salió hacia el SRI todavía: se descarta el registro.
				resultado.put("etapa", "GENERACION_XML");
				resultado.put("mensaje", "Error al generar o firmar el XML de la retención V2: " + e.getMessage());
				resultado.put("error", e.getMessage());
				try {
					self().eliminarRetencionV2NoEmitida(idRetencion);
				} catch (Throwable delEx) {
					System.err.println("⚠ No se pudo eliminar la retención V2 no emitida "
							+ idRetencion + ": " + delEx.getMessage());
				}
				return resultado;
			}

			// ── PASO 4: Autorizar ante el SRI ──────────────────────────────────
			System.out.println("PASO 4: Autorizando ante el SRI...");
			String resultadoAutorizacion;
			byte[] pdfBytesParaEmail = null; // Bytes del PDF generado en autorizarRetencionV2
			try {
				java.util.Map<String, Object> resultadoAuth = self().autorizarRetencionV2(
						idFacturador, ambiente, conectaSRI, clave,
						idRetencion, xmlFirmado, destinatario, pathLogo);
				resultadoAutorizacion = (String) resultadoAuth.get("mensaje");
				pdfBytesParaEmail = (byte[]) resultadoAuth.get("pdfBytes");
			} catch (Throwable e) {
				// El XML ya salió firmado: el SRI PUEDE haberlo recibido. No se
				// borra nada — la retención queda con su clave para reconciliar
				// después con consultarYActualizarEstadoRetencionV2.
				resultado.put("etapa", "ERROR_AUTORIZACION_SRI");
				resultado.put("idRetencion", idRetencion);
				resultado.put("mensaje", "Error al comunicarse con el SRI: " + e.getMessage()
						+ ". La retención quedó grabada con clave " + clave
						+ "; consulte su estado en el SRI para completar el proceso.");
				resultado.put("error", e.getMessage());
				return resultado;
			}

			resultado.put("autorizacion", resultadoAutorizacion);
			System.out.println(">>> Respuesta completa autorización RTV2: [" + resultadoAutorizacion + "]");

			boolean autorizada = resultadoAutorizacion != null
					&& resultadoAutorizacion.contains("AUTORIZADO");

			if (!autorizada) {
				// DEVUELTA = el SRI rechazó el XML en recepción por errores de
				// formato/estructura: el comprobante NO quedó en el SRI, así que
				// tampoco debe quedar en BD → se elimina explícitamente.
				if (resultadoAutorizacion != null && resultadoAutorizacion.contains("DEVUELTA")) {
					System.err.println("✗ RTV2 DEVUELTA por el SRI (error de formato XML). Eliminando el registro.");
					resultado.put("exito",   false);
					resultado.put("etapa",   "XML_DEVUELTO");
					resultado.put("estado",  "DEVUELTA");
					resultado.put("mensaje", "El SRI rechazó el XML de la retención V2 por errores de formato. "
							+ "Detalle: " + resultadoAutorizacion);
					try {
						self().eliminarRetencionV2NoEmitida(idRetencion);
					} catch (Throwable delEx) {
						System.err.println("⚠ No se pudo eliminar la retención V2 devuelta "
								+ idRetencion + ": " + delEx.getMessage());
					}
					return resultado;
				}
				// Cualquier otro caso (NO_AUTORIZADO, etc.) → registro queda como evidencia.
				System.err.println("✗ RTV2 no autorizada por el SRI: " + resultadoAutorizacion);
				resultado.put("exito",   false);
				resultado.put("etapa",   "AUTORIZACION_SRI");
				resultado.put("estado",  "NO_AUTORIZADO");
				resultado.put("mensaje", "La retención V2 fue enviada al SRI pero no fue autorizada. "
						+ "Respuesta: " + resultadoAutorizacion);
				return resultado;
			}

			System.out.println("✓ Retención V2 AUTORIZADA por el SRI.");
			resultado.put("estado", "AUTORIZADO");

			// ── PASO 5 + 5.1: asiento contable y cruce con la factura ─────────
			// Extraído a cerrarContabilidadYCruceRetencionV2 (ítem 21, 2026-09-10): el mismo
			// cierre lo necesita reenviarRetencionV2AlSri cuando el SRI autoriza recién en un
			// reenvío, no en el primer intento -- ver el javadoc del método.
			cerrarContabilidadYCruceRetencionV2(idRetencion, resultado);

		// ── PASO 6: Enviar correo electrónico ─────────────────────────────
		System.out.println("PASO 6: Enviando email al proveedor...");
		try {
			if (destinatario != null && !destinatario.trim().isEmpty()) {
				String resourcesPath = getBaseUploadDirectory() + "resources/" + idFacturador;
				String xmlAutorizado = null;
				try {
					java.nio.file.Path pXml = java.nio.file.Paths.get(
							resourcesPath + "/rtv2/a/" + clave + ".xml");
					if (java.nio.file.Files.exists(pXml))
						xmlAutorizado = new String(java.nio.file.Files.readAllBytes(pXml), "UTF-8");
				} catch (Exception ioEx) {
					System.err.println("⚠ No se pudo leer el XML para el email: " + ioEx.getMessage());
				}
				// Usar directamente los bytes del PDF que retornó autorizarRetencionV2
				// en lugar de intentar leerlos del disco, evitando problemas de sincronización
				String razonSocial = retencion.getFacturador() != null
						? nvl(retencion.getFacturador().getRazonSocial(),
							  nvl(retencion.getFacturador().getNombre(), "")) : "";
				emailFacturaService.enviarFacturaAutorizada(
						destinatario, nvl(retencion.getNumero(), clave),
						clave, razonSocial, "Retención", xmlAutorizado, pdfBytesParaEmail);
				resultado.put("emailEnviado", true);
				System.out.println("✓ Email enviado a: " + destinatario);
			} else {
				resultado.put("emailEnviado", false);
				System.out.println("ℹ Email omitido: sin dirección de correo del proveedor.");
			}
		} catch (Exception mailEx) {
			resultado.put("advertenciaEmail",
					"Retención V2 autorizada pero no se pudo enviar el email: "
					+ mailEx.getMessage() + ". Reenvíe manualmente.");
			System.err.println("⚠ Error enviando email: " + mailEx.getMessage());
		}

			// Refrescar la retención que se devuelve al frontend: el estado, la
			// autorización y el asiento se escribieron en transacciones aparte,
			// así que la instancia en memoria quedó desactualizada.
			try {
				RetencionV2 refrescada = retencionV2DaoService.selectById(
						idRetencion, NombreEntidadesCobro.RETENCION_V2);
				if (refrescada != null) resultado.put("retencion", refrescada);
			} catch (Throwable refEx) {
				System.err.println("⚠ No se pudo refrescar la retención V2 para la respuesta: "
						+ refEx.getMessage());
			}

			// ── FIN ────────────────────────────────────────────────────────────
			// La retención está autorizada por el SRI: el proceso es exitoso
			// aunque alguna etapa posterior haya quedado pendiente.
			boolean hayPendientes = Boolean.TRUE.equals(resultado.get("contabilidadPendiente"))
					|| Boolean.TRUE.equals(resultado.get("cruceFacturaPendiente"));
			resultado.put("exito",   true);
			resultado.put("etapa",   hayPendientes ? "COMPLETADO_CON_PENDIENTES" : "COMPLETADO");
			resultado.put("mensaje", hayPendientes
					? "Retención V2 autorizada por el SRI, pero quedaron etapas pendientes. "
						+ "Revise las advertencias."
					: "Retención V2 procesada y autorizada exitosamente.");
			System.out.println("=== PROCESO COMPLETO DE RETENCIÓN V2 FINALIZADO"
					+ (hayPendientes ? " (CON PENDIENTES)" : "") + " ===");

		} catch (Exception e) {
			// Sin transacción propia no hay nada que reversar: lo ya confirmado
			// (retención, autorización, asiento) se conserva a propósito.
			System.err.println("ERROR inesperado en procesarRetencionV2Completa: " + e.getMessage());
			e.printStackTrace();
			resultado.put("exito",   false);
			resultado.put("etapa",   "ERROR_INESPERADO");
			resultado.put("error",   e.getMessage());
			resultado.put("mensaje", "Error inesperado al procesar la retención V2: " + e.getMessage());
		throw e;
	}
	return resultado;
}

@Override
public java.util.List<java.util.Map<String, Object>> movimientosRelacionadosRetencionV2(Long idRetencion)
		throws Throwable {
	System.out.println("=== movimientosRelacionadosRetencionV2 | idRetencion=" + idRetencion + " ===");
	java.util.List<java.util.Map<String, Object>> lista = new java.util.ArrayList<>();
	if (idRetencion == null) {
		return lista;
	}
	for (com.saa.model.cxp.AplicacionPagoCxp aplicacion :
			aplicacionPagoCxpDaoService.selectActivasByDocumento("RETENCION_V2", idRetencion)) {
		java.util.Map<String, Object> fila = new java.util.HashMap<>();
		fila.put("idAplicacion", aplicacion.getId());
		fila.put("idFacturaCompra", aplicacion.getFacturaCompra() != null
				? aplicacion.getFacturaCompra().getId() : null);
		fila.put("montoAplicado", aplicacion.getMontoAplicado());
		fila.put("fechaAplicacion", aplicacion.getFechaAplicacion() != null
				? aplicacion.getFechaAplicacion().toString() : null);
		lista.add(fila);
	}
	return lista;
}

@Override
public java.util.Map<String, Object> anularRetencionV2(Long idRetencion, String motivo, String usuario,
		Long idUsuario, boolean anularEnCascada) throws Throwable {
		// U-3: lo primero, el usuario que anula existe (antes, vacío se grababa como «SISTEMA»).
		usuario = usuarioValidacionService.validar(usuario);
	System.out.println("=== anularRetencionV2 | idRetencion=" + idRetencion + " | usuario=" + usuario
			+ " | anularEnCascada=" + anularEnCascada + " ===");

	java.util.Map<String, Object> resultado = new java.util.HashMap<>();
	resultado.put("exito", false);

	// 1. Cargar la retención V2
	RetencionV2 retencion = retencionV2DaoService.selectById(idRetencion, NombreEntidadesCobro.RETENCION_V2);
	if (retencion == null) {
		resultado.put("mensaje", "Retención V2 con ID " + idRetencion + " no encontrada.");
		return resultado;
	}

	// 2. Validar que no esté ya anulada
	if (Long.valueOf(com.saa.rubros.Estado.INACTIVO).equals(retencion.getEstado())) {
		resultado.put("mensaje", "La retención V2 ya se encuentra anulada.");
		return resultado;
	}

	// 3. Datos de anulación
	String usuarioAnulacion = usuario; // validado al entrar al método
	String motivoFinal      = (motivo  != null && !motivo.trim().isEmpty())  ? motivo.trim()  : "Anulación manual";
	java.time.LocalDateTime ahora = java.time.LocalDateTime.now();

	// 3.5. Movimientos relacionados (ítem 15, 2026-08-28): esta retención V2 reduce
	// facturas de compra vía AplicacionPagoCxp; no se anula en silencio si tiene
	// aplicaciones activas, salvo que se pida cascada explícitamente.
	java.util.List<com.saa.model.cxp.AplicacionPagoCxp> movimientos =
			aplicacionPagoCxpDaoService.selectActivasByDocumento("RETENCION_V2", idRetencion);
	if (!movimientos.isEmpty()) {
		if (!anularEnCascada) {
			StringBuilder detalle = new StringBuilder();
			for (com.saa.model.cxp.AplicacionPagoCxp m : movimientos) {
				if (detalle.length() > 0) detalle.append("; ");
				detalle.append("factura compra ")
						.append(m.getFacturaCompra() != null ? m.getFacturaCompra().getId() : "?")
						.append(" por $").append(m.getMontoAplicado())
						.append(" (id aplicación ").append(m.getId()).append(")");
			}
			throw new IncomeException("No se puede anular la retención V2 " + idRetencion
					+ ": tiene " + movimientos.size() + " movimiento(s) relacionado(s) sin reversar: "
					+ detalle + ". Reenvíe la anulación con anularEnCascada=true para reversarlos "
					+ "todos junto con la retención.");
		}
		int reversadas = 0;
		for (com.saa.model.cxp.AplicacionPagoCxp m : movimientos) {
			aplicacionPagoCxpService.revertirAplicacion(m.getId(),
					"Anulación en cascada de la retención V2 " + idRetencion + ": " + motivoFinal, idUsuario);
			reversadas++;
		}
		resultado.put("aplicacionesReversadas", reversadas);
		System.out.println("✓ Aplicaciones de pago reversadas: " + reversadas);
	}

	// 4. Anular asiento contable vinculado (si existe)
	if (retencion.getAsiento() != null && retencion.getAsiento().getCodigo() != null) {
		// U-5b: sin try/catch: si el asiento falla, falla el proceso entero (nada queda sin asiento).
		com.saa.model.cnt.Asiento asiento = em.find(
				com.saa.model.cnt.Asiento.class, retencion.getAsiento().getCodigo());
		if (asiento != null && !Long.valueOf(com.saa.rubros.EstadoAsiento.ANULADO).equals(asiento.getEstado())) {
			asiento.setEstado(Long.valueOf(com.saa.rubros.EstadoAsiento.ANULADO));
			asiento.setMotivoAnulacion(motivoFinal);
			asiento.setFechaAnulacion(ahora);
			asiento.setUsuarioAnulacion(usuarioAnulacion);
			asientoService.anulaAsientoDeDocumento(asiento); // C17: período cerrado -> reverso en período abierto
			em.flush();
			System.out.println("✓ Asiento contable anulado: " + asiento.getCodigo());
			resultado.put("asientoAnulado", asiento.getCodigo());
		}
	}

	// 5. Anular la retención V2 y registrar datos de anulación
	retencion.setEstado(Long.valueOf(com.saa.rubros.Estado.INACTIVO));
	retencion.setEstadoEmision(3L); // 3 = ANULADA
	retencion.setMotivoAnulacion(motivoFinal);
	retencion.setFechaAnulacion(ahora);
	retencion.setUsuarioAnulacion(usuarioAnulacion);
	retencionV2DaoService.save(retencion, retencion.getId());
	em.flush();

	System.out.println("✓ Retención V2 anulada: " + idRetencion
			+ " | Motivo: " + motivoFinal + " | Usuario: " + usuarioAnulacion);

	resultado.put("exito", true);
	resultado.put("mensaje", "Retención V2 N° " + nvl(retencion.getNumero(), String.valueOf(idRetencion))
			+ " anulada correctamente.");
	resultado.put("idRetencion", idRetencion);
	resultado.put("motivoAnulacion", motivoFinal);
	resultado.put("fechaAnulacion", ahora.toString());
	resultado.put("usuarioAnulacion", usuarioAnulacion);

	return resultado;
}

// =========================================================================
// consultarYActualizarEstadoRetencionV2
// =========================================================================
@Override
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public java.util.Map<String, Object> consultarYActualizarEstadoRetencionV2(Long idRetencion) throws Throwable {
	System.out.println("=== consultarYActualizarEstadoRetencionV2 | idRetencion=" + idRetencion + " ===");
	java.util.Map<String, Object> resultado = new java.util.HashMap<>();
	resultado.put("exito", false);

	// 1. Cargar la retención V2
	RetencionV2 retencion = retencionV2DaoService.selectById(idRetencion, NombreEntidadesCobro.RETENCION_V2);
	if (retencion == null) {
		resultado.put("mensaje", "Retención V2 con ID " + idRetencion + " no encontrada.");
		return resultado;
	}
	if (com.saa.ejb.cxc.util.ComprobanteAnulado.es(retencion.getEstado(), retencion.getEstadoEmision())) {
		resultado.put("estado", "ANULADA");
		resultado.put("estadoActual", retencion.getEstado());
		resultado.put("mensaje", com.saa.ejb.cxc.util.ComprobanteAnulado.mensaje("la retención"));
		return resultado;
	}
	if (retencion.getClave() == null || retencion.getClave().isEmpty()) {
		resultado.put("mensaje", "La retención V2 no tiene clave de acceso registrada.");
		return resultado;
	}

	Long ambiente = retencion.getAmbiente() != null ? retencion.getAmbiente() : 1L;
	String clave = retencion.getClave();
	Long idFacturador = retencion.getFacturador() != null ? retencion.getFacturador().getId() : null;
	resultado.put("clave", clave);
	resultado.put("estadoActual", retencion.getEstado());

	// 2. Consultar estado al SRI
	String urlWS2 = ambiente == 2L
			? "https://cel.sri.gob.ec/comprobantes-electronicos-ws/AutorizacionComprobantesOffline?wsdl"
			: "https://celcer.sri.gob.ec/comprobantes-electronicos-ws/AutorizacionComprobantesOffline?wsdl";
	System.out.println(">>> Consultando estado al SRI: " + urlWS2);

	ResultadoAutorizacion ra;
	try {
		ra = llamarAutorizacionSRI(urlWS2, clave);
	} catch (Exception e) {
		resultado.put("mensaje", "Error al consultar el estado en el SRI: " + e.getMessage());
		resultado.put("error", e.getMessage());
		return resultado;
	}

	resultado.put("estadoSRI", ra.estado);
	resultado.put("numeroAutorizacion", ra.numeroAutorizacion);
	resultado.put("fechaAutorizacion", ra.fechaAutorizacion);
	System.out.println(">>> Estado SRI: " + ra.estado);

	if (!"AUTORIZADO".equals(ra.estado)) {
		resultado.put("mensaje", "El SRI indica que la retención V2 NO está autorizada. Estado: " + ra.estado
				+ " | " + nvl(ra.mensaje, "") + " " + nvl(ra.informacionAdicional, ""));
		return resultado;
	}

	// 3. SRI devuelve AUTORIZADO → actualizar retención (transacción propia)
	boolean actualizada = false;
	try {
		actualizada = self().marcarRetencionV2Autorizada(
				idRetencion, ra.numeroAutorizacion, ra.fechaAutorizacion, ra.comprobanteXML);
	} catch (Throwable e) {
		resultado.put("mensaje", "El SRI autorizó la retención pero no se pudo actualizar su estado: "
				+ e.getMessage());
		resultado.put("error", e.getMessage());
		System.err.println("⚠ Error actualizando estado de la retención V2: " + e.getMessage());
		return resultado;
	}
	resultado.put("retencionActualizada", actualizada);

	// 4. Generar asiento contable si no tiene (transacción propia)
	//    Este endpoint es el punto de recuperación: completa lo que haya
	//    quedado pendiente en la emisión — asiento y/o cruce con la factura.
	boolean asientoGenerado = false;
	boolean asientoDisponible = false;
	System.out.println("PASO 4: Generando asiento contable...");
	try {
		java.util.Map<String, Object> resAsiento = self().generarContabilidadRetencionV2(idRetencion);
		asientoGenerado   = Boolean.TRUE.equals(resAsiento.get("generado"));
		asientoDisponible = Boolean.TRUE.equals(resAsiento.get("aplica"));
		if (Boolean.TRUE.equals(resAsiento.get("yaExistia"))) {
			resultado.put("asientoExistente", resAsiento.get("numeroAlterno"));
			System.out.println("ℹ La retención V2 ya tenía asiento contable: "
					+ resAsiento.get("numeroAlterno"));
		} else if (asientoGenerado) {
			resultado.put("asiento", resAsiento.get("numeroAlterno"));
			resultado.put("idAsiento", resAsiento.get("idAsiento"));
		}
	} catch (Throwable e) {
		resultado.put("contabilidadPendiente", true);
		resultado.put("advertenciaAsiento",
				"Retención V2 autorizada pero error al generar el asiento contable: " + e.getMessage());
		System.err.println("⚠ Error en asiento contable: " + e.getMessage());
	}
	resultado.put("asientoGenerado", asientoGenerado);

	// 4.1. Registrar el cruce con la factura de compra si aún está pendiente
	if (asientoDisponible) {
		try {
			java.util.Map<String, Object> resAplicacion = self().aplicarPagoRetencionV2(idRetencion);
			resultado.put("aplicacionPago", resAplicacion.get("idAplicacion"));
			if (Boolean.TRUE.equals(resAplicacion.get("sinMontoACruzar"))) {
				// Retención de total 0,00: no hay cruce que completar, y no es un pendiente.
				resultado.put("sinMontoACruzar", true);
			} else if (Boolean.TRUE.equals(resAplicacion.get("aplicado"))) {
				System.out.println("✓ Cruce con la factura de compra completado.");
			}
		} catch (Throwable e) {
			resultado.put("cruceFacturaPendiente", true);
			resultado.put("advertenciaAplicacion",
					"No se pudo registrar el cruce con la factura de compra: " + e.getMessage()
					+ ". El cruce sigue PENDIENTE.");
			System.err.println("⚠ Error al registrar el cruce con la factura: " + e.getMessage());
		}
	}

	// 5. Enviar email con XML autorizado (y PDF si existe en disco)
	System.out.println("PASO 5: Enviando email al proveedor...");
	String destinatario = null;
	if (retencion.getProveedor() != null) destinatario = retencion.getProveedor().getEmail();
	try {
		if (destinatario != null && !destinatario.trim().isEmpty() && idFacturador != null) {
			String resourcesPath = getBaseUploadDirectory() + "resources/" + idFacturador;
			String xmlAutorizado = null;
			byte[] pdfBytes = null;
			try {
				java.nio.file.Path pXml = java.nio.file.Paths.get(resourcesPath + "/docs/a/" + clave + ".xml");
				if (java.nio.file.Files.exists(pXml))
					xmlAutorizado = new String(java.nio.file.Files.readAllBytes(pXml), "UTF-8");
				// Intentar leer PDF si existe (las retenciones V2 pueden tener PDF generado previamente)
				java.nio.file.Path pPdf = java.nio.file.Paths.get(resourcesPath + "/docs/a/" + clave + ".pdf");
				if (java.nio.file.Files.exists(pPdf)) {
					pdfBytes = java.nio.file.Files.readAllBytes(pPdf);
					System.out.println("✓ PDF RIDE leído desde disco.");
				}
			} catch (Exception ioEx) {
				System.err.println("⚠ Error leyendo archivos para email: " + ioEx.getMessage());
			}
			String razonSocial = retencion.getFacturador() != null
					? nvl(retencion.getFacturador().getRazonSocial(), nvl(retencion.getFacturador().getNombre(), "")) : "";
			emailFacturaService.enviarFacturaAutorizada(
					destinatario, nvl(retencion.getNumero(), clave),
					clave, razonSocial, "Retención V2", xmlAutorizado, pdfBytes);
			resultado.put("emailEnviado", true);
			resultado.put("emailDestinatario", destinatario);
			System.out.println("✓ Email enviado a: " + destinatario);
		} else {
			resultado.put("emailEnviado", false);
			System.out.println("ℹ Email omitido: no hay dirección de correo del proveedor.");
		}
	} catch (Exception mailEx) {
		resultado.put("advertenciaEmail",
				"Retención V2 autorizada pero no se pudo enviar el email: " + mailEx.getMessage());
		resultado.put("emailEnviado", false);
		System.err.println("⚠ Error enviando email: " + mailEx.getMessage());
	}

	resultado.put("exito", true);
	resultado.put("mensaje", "Retención V2 verificada en el SRI: AUTORIZADA."
			+ (actualizada ? " Estado actualizado." : "")
			+ (asientoGenerado ? " Asiento contable generado." : "")
			+ (Boolean.TRUE.equals(resultado.get("emailEnviado")) ? " Email enviado a " + destinatario + "." : ""));
	System.out.println("=== consultarYActualizarEstadoRetencionV2 COMPLETADO ===");
	return resultado;
}
}
