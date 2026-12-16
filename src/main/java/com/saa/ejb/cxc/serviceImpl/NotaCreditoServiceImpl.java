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
import com.saa.ejb.cxc.dao.NotaCreditoDaoService;
import com.saa.ejb.cxc.dao.PathNotaCreditoDaoService;
import com.saa.ejb.cxc.service.NotaCreditoService;
import com.saa.ejb.reporte.service.ReporteService;
import com.saa.ejb.signature.service.SignatureService;
import com.saa.model.cxc.DetalleNotaCredito;
import com.saa.model.cxc.NotaCredito;
import com.saa.model.cxc.NombreEntidadesCobro;
import com.saa.model.cxc.PathNotaCredito;
import com.saa.rubros.Estado;
import jakarta.annotation.Resource;
import jakarta.ejb.EJB;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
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
public class NotaCreditoServiceImpl implements NotaCreditoService {

	/** U-3: todo proceso que graba valida el usuario PRIMERO. */
	@jakarta.ejb.EJB
	private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;
	@EJB
	private NotaCreditoDaoService notaCreditoDaoService;
	
	@EJB
	private PathNotaCreditoDaoService pathNotaCreditoDaoService;
	
	@EJB
	private SignatureService signatureService;

	@EJB
	private com.saa.ejb.cnt.service.AsientoContableService asientoContableService;

	@EJB
	private com.saa.ejb.cxc.service.AplicacionPagoCxcService aplicacionPagoCxcService;

	@EJB
	private com.saa.ejb.cxc.dao.AplicacionPagoCxcDaoService aplicacionPagoCxcDaoService;

	@Resource
	private SessionContext sessionContext;

	/**
	 * Referencia al propio bean pasando por el contenedor, para que los
	 * @TransactionAttribute de las etapas se apliquen de verdad. Una llamada
	 * directa a this.metodo() se salta los interceptores y correría en la
	 * transacción del llamador.
	 * @return : Vista local de este mismo EJB
	 */
	private NotaCreditoService self() {
		return sessionContext.getBusinessObject(NotaCreditoService.class);
	}

	@EJB
	private ReporteService reporteService;

	@EJB
	private com.saa.ejb.cxc.service.EmailFacturaService emailFacturaService;

	@EJB
	private com.saa.basico.ejb.DetalleRubroService detalleRubroService;

	/** Lote 13 (VCN #11): tarifa de IVA del catalogo. */
	@jakarta.ejb.EJB
	private com.saa.ejb.cnt.service.TarifaIvaService tarifaIvaService;

	@PersistenceContext
	private EntityManager em;

	/** C17: anulación del asiento con la regla de período cerrado (reverso en período abierto). */
	@jakarta.ejb.EJB
	private com.saa.ejb.cnt.service.AsientoService asientoService;
	
	@Override
	public NotaCredito selectById(Long id) throws Throwable {
		System.out.println("Ingresa al selectById NotaCredito con id: " + id);
		return notaCreditoDaoService.selectById(id, NombreEntidadesCobro.NOTA_CREDITO);
	}
	@Override
	public void remove(List<Long> id) throws Throwable {
		System.out.println("Ingresa al metodo remove[] de NotaCreditoService");
		NotaCredito entidad = new NotaCredito();
		for (Long registro : id) {
			com.saa.model.cxc.NotaCredito existente = em.find(com.saa.model.cxc.NotaCredito.class, registro);
			if (existente != null) {
				com.saa.ejb.cxc.util.ComprobanteConNumero.exigirSinNumero(registro, existente.getNumero(), "la nota de crédito");
			}
			notaCreditoDaoService.remove(entidad, registro);
		}
	}
	@Override
	public void save(List<NotaCredito> lista) throws Throwable {
		System.out.println("Ingresa al metodo save de NotaCreditoService");
		for (NotaCredito registro : lista) {
			notaCreditoDaoService.save(registro, registro.getId());
		}
	}
	@Override
	public List<NotaCredito> selectAll() throws Throwable {
		System.out.println("Ingresa al metodo selectAll NotaCreditoService");
		List<NotaCredito> result = notaCreditoDaoService.selectAll(NombreEntidadesCobro.NOTA_CREDITO);
		if (result.isEmpty()) {
			throw new IncomeException("Busqueda total NotaCredito no devolvio ningun registro");
		}
		return result;
	}
	@Override
	public NotaCredito saveSingle(NotaCredito entidad) throws Throwable {
		System.out.println("saveSingle - NotaCredito");
		
		// Si es una nueva nota de crédito, generar campos automáticos
		if (entidad.getId() == null) {
			entidad.setEstado(Long.valueOf(Estado.ACTIVO));
			
			// Validar que tenga los datos necesarios
			if (entidad.getPtoEmision() == null || entidad.getPtoEmision().getId() == null) {
				throw new IncomeException("Debe especificar un punto de emisión para la nota de crédito");
			}
			if (entidad.getFacturador() == null || entidad.getFacturador().getId() == null) {
				throw new IncomeException("Debe especificar un facturador para la nota de crédito");
			}
			if (entidad.getTitular() == null || entidad.getTitular().getCodigo() == null) {
				throw new IncomeException("Debe especificar un titular para la nota de crédito");
			}

			// Constantes según SRI
			String tipoComprobante = "04"; // Nota de Crédito
			String tipoEmision = "1"; // Emisión Normal
			
			// Obtener ambiente desde el facturador (BD) — fuente autoritativa por seguridad
			com.saa.model.cxc.Facturador facturadorDB = em.find(com.saa.model.cxc.Facturador.class, entidad.getFacturador().getId());
			Long ambiente;
			if (facturadorDB != null && facturadorDB.getAmbiente() != null) {
				ambiente = facturadorDB.getAmbiente();
				System.out.println("Ambiente tomado del facturador (BD): " + ambiente
						+ (ambiente == 2L ? " (PRODUCCIÓN)" : " (PRUEBAS)"));
			} else {
				ambiente = entidad.getAmbiente() != null ? entidad.getAmbiente() : 1L;
				System.out.println("⚠ Facturador sin ambiente configurado en BD, usando valor recibido: " + ambiente);
			}
			entidad.setAmbiente(ambiente); // sincronizar el valor correcto en la entidad
			
			try {
				// 1. Obtener secuencial
				String secuencial = obtenerSecuencial(entidad.getPtoEmision().getId(), tipoComprobante);
				entidad.setSecuencial(secuencial);
				
				// 2. Generar número
				String numero = entidad.getNumEstablecimiento() + "-" + 
						entidad.getNumPtoEmision() + "-" + secuencial;
				entidad.setNumero(numero);
				
				// 3. Generar clave de acceso
				String clave = generarClaveAcceso(entidad, tipoComprobante, ambiente, tipoEmision, secuencial);
				entidad.setClave(clave);
				
				// 4. Establecer tipo de comprobante
				entidad.setTipoComprobante(tipoComprobante);
				
				// 5. Establecer estado de emisión inicial
				if (entidad.getEstadoEmision() == null) {
					entidad.setEstadoEmision(1L);
				}
				
			} catch (Exception e) {
				System.err.println("ERROR al generar campos automáticos de nota de crédito: " + e.getMessage());
				e.printStackTrace();
				throw new IncomeException("Error al generar datos de la nota de crédito: " + e.getMessage());
			}
		}
		
		entidad = notaCreditoDaoService.save(entidad, entidad.getId());
		return entidad;
	}
	@Override
	public List<NotaCredito> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
		System.out.println("Ingresa al metodo selectByCriteria NotaCreditoService");
		List<NotaCredito> result = notaCreditoDaoService.selectByCriteria(datos, NombreEntidadesCobro.NOTA_CREDITO);
		if (result.isEmpty()) {
			throw new IncomeException("Busqueda por criterio NotaCredito no devolvio ningun registro");
		}
		return result;
	}
	
	@Override
	public String[] generarXMLNotaCredito(String clave, Long ambiente) throws Throwable {
		System.out.println("Ingresa al metodo generarXMLNotaCredito con clave: " + clave + " y ambiente: " + ambiente);
		
		try {
			String sqlNotaCredito = "SELECT nc FROM NotaCredito nc WHERE nc.clave = :clave";
			Query query = em.createQuery(sqlNotaCredito);
			query.setParameter("clave", clave);
			NotaCredito notaCredito = (NotaCredito) query.getSingleResult();
			
			if (notaCredito == null) {
				throw new IncomeException("NotaCredito con clave " + clave + " no encontrada");
			}
			
			Long idFacturador = notaCredito.getFacturador().getId();
			
			String sqlEstab = "SELECT e.direccion FROM PuntoEmision pe " +
					"JOIN pe.establecimiento e WHERE pe.id = :ptoEmisionId";
			Query queryEstab = em.createQuery(sqlEstab);
			queryEstab.setParameter("ptoEmisionId", notaCredito.getPtoEmision().getId());
			String dirEstablecimiento = (String) queryEstab.getSingleResult();
			
			String sqlDetalle = "SELECT d FROM DetalleNotaCredito d WHERE d.notaCredito.id = :notaCreditoId";
			Query queryDetalle = em.createQuery(sqlDetalle);
			queryDetalle.setParameter("notaCreditoId", notaCredito.getId());
			@SuppressWarnings("unchecked")
			List<Object> detalles = queryDetalle.getResultList();
			
			String xmlContent = generarXMLContentNotaCredito(notaCredito, dirEstablecimiento, detalles, ambiente);
			
			String pathRelativo = "resources/" + idFacturador + "/ntcr/g/" + clave + ".xml";
			String baseUploadDir = getBaseUploadDirectory();
			String pathAbsoluto = baseUploadDir + pathRelativo;
			
			System.out.println("Guardando XML NotaCredito en: " + pathAbsoluto);
			
			Path path = Paths.get(pathAbsoluto);
			Files.createDirectories(path.getParent());
			Files.write(path, xmlContent.getBytes("UTF-8"));
			
			System.out.println("✓ XML NotaCredito generado correctamente en: " + pathAbsoluto);
			
			return new String[]{"OK", pathRelativo, pathAbsoluto};
			
		} catch (Exception e) {
			e.printStackTrace();
			throw new IncomeException("Error al generar XML NotaCredito: " + e.getMessage());
		}
	}
	
	private String generarXMLContentNotaCredito(NotaCredito notaCredito, String dirEstablecimiento,
			List<Object> detalles, Long ambiente) throws Exception {
		
		StringWriter stringWriter = new StringWriter();
		XMLOutputFactory factory = XMLOutputFactory.newInstance();
		XMLStreamWriter writer = factory.createXMLStreamWriter(stringWriter);
		DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy");
		
		// NO escribir declaración XML: el proceso de firma la agrega automáticamente
		
		writer.writeStartElement("notaCredito");
		writer.writeAttribute("id", "comprobante");  // SIEMPRE "comprobante" según estándar SRI
		writer.writeAttribute("version", "1.0.0");
		writer.writeCharacters("\n");
		
		// infoTributaria
		writeInfoTributaria(writer, notaCredito, "04", ambiente);
		
		// infoNotaCredito
		writer.writeCharacters("  ");
		writer.writeStartElement("infoNotaCredito");
		writer.writeCharacters("\n");
		
		writeElement(writer, "fechaEmision", notaCredito.getFecha().format(dateFormatter), 4);
		writeElement(writer, "dirEstablecimiento", nvl(dirEstablecimiento, ""), 4);

		// tipoIdentificacionComprador — igual que Factura: usar detalleRubroService
		// para obtener el código SRI real del rubro (ej: "04", "05", "06")
		String tipoIdNc = "05"; // valor por defecto (cédula)
		try {
			if (notaCredito.getTitular().getRubroTipoIdentificacionP() != null
					&& notaCredito.getTitular().getRubroTipoIdentificacionH() != null) {
				String valorAlfa = detalleRubroService.selectValorStringByRubAltDetAlt(
						notaCredito.getTitular().getRubroTipoIdentificacionP().intValue(),
						notaCredito.getTitular().getRubroTipoIdentificacionH().intValue());
				if (valorAlfa != null && !valorAlfa.isEmpty()) {
					// SRI exige siempre 2 dígitos: "04", "05", "06", etc.
					tipoIdNc = valorAlfa.length() == 1 ? "0" + valorAlfa : valorAlfa;
				}
			}
		} catch (Throwable e) {
			System.err.println("⚠ Error al obtener tipoIdentificación NC, usando default 05: " + e.getMessage());
		}
		writeElement(writer, "tipoIdentificacionComprador", tipoIdNc, 4);
		writeElement(writer, "razonSocialComprador", com.saa.ejb.cxc.util.NombreTitular.requerido(notaCredito.getTitular(), "cliente"), 4);
		writeElement(writer, "identificacionComprador", nvl(notaCredito.getTitular().getIdentificacion(), ""), 4);
		
		if (notaCredito.getFacturador().getContribuyenteEspecial() != null && 
				!notaCredito.getFacturador().getContribuyenteEspecial().isEmpty()) {
			writeElement(writer, "contribuyenteEspecial", notaCredito.getFacturador().getContribuyenteEspecial(), 4);
		}
		
		String obligado = (notaCredito.getFacturador().getContabilidad() != null && 
				notaCredito.getFacturador().getContabilidad() == 1) ? "SI" : "NO";
		writeElement(writer, "obligadoContabilidad", obligado, 4);
		
		writeElement(writer, "codDocModificado", nvl(notaCredito.getTipoDocModificado(), ""), 4);
		writeElement(writer, "numDocModificado", nvl(notaCredito.getNumDocModificado(), ""), 4);
		writeElement(writer, "fechaEmisionDocSustento", notaCredito.getFechaEmisionDM().format(dateFormatter), 4);
		
		Double totalSinImpuestos = sumNulls(notaCredito.getSubtotal(), notaCredito.getSubcero());
		writeElement(writer, "totalSinImpuestos", formatDecimal(totalSinImpuestos), 4);
		writeElement(writer, "valorModificacion", formatDecimal(notaCredito.getTotal()), 4);
		writeElement(writer, "moneda", "DOLAR", 4);
		
		// totalConImpuestos
		writeTotalConImpuestos(writer, notaCredito);

		// motivo — campo requerido por el SRI dentro de infoNotaCredito
		writeElement(writer, "motivo", nvl(notaCredito.getObservacion(), "Nota de Crédito"), 4);
		
		writer.writeCharacters("  ");
		writer.writeEndElement(); // infoNotaCredito
		writer.writeCharacters("\n");
		
		// detalles
		writeDetalles(writer, detalles);
		
		// infoAdicional
		writeInfoAdicional(writer, notaCredito);
		
		writer.writeEndElement(); // notaCredito
		writer.writeEndDocument();
		writer.close();
		
		return stringWriter.toString();
	}
	
	private void writeInfoTributaria(XMLStreamWriter writer, NotaCredito notaCredito, 
			String tipoDoc, Long ambiente) throws Exception {
		writer.writeCharacters("  ");
		writer.writeStartElement("infoTributaria");
		writer.writeCharacters("\n");
		
		writeElement(writer, "ambiente", String.valueOf(ambiente), 4);
		writeElement(writer, "tipoEmision", "1", 4);
		writeElement(writer, "razonSocial", nvl(notaCredito.getFacturador().getRazonSocial(), ""), 4);
		writeElement(writer, "nombreComercial", nvl(notaCredito.getFacturador().getNombre(), ""), 4);
		writeElement(writer, "ruc", nvl(notaCredito.getFacturador().getNumDoc(), ""), 4);
		writeElement(writer, "claveAcceso", nvl(notaCredito.getClave(), ""), 4);
		writeElement(writer, "codDoc", tipoDoc, 4);
		writeElement(writer, "estab", nvl(notaCredito.getNumEstablecimiento(), ""), 4);
		writeElement(writer, "ptoEmi", nvl(notaCredito.getNumPtoEmision(), ""), 4);
		writeElement(writer, "secuencial", nvl(notaCredito.getSecuencial(), ""), 4);
		writeElement(writer, "dirMatriz", nvl(notaCredito.getFacturador().getDireccion(), ""), 4);
		
		if (notaCredito.getFacturador().getMicroEmpresa() != null && notaCredito.getFacturador().getMicroEmpresa() == 1) {
			writeElement(writer, "regimenMicroempresas", "CONTRIBUYENTE RÉGIMEN MICROEMPRESAS", 4);
		}
		if (notaCredito.getFacturador().getAgenteRetencion() != null && !notaCredito.getFacturador().getAgenteRetencion().isEmpty()) {
			writeElement(writer, "agenteRetencion", notaCredito.getFacturador().getAgenteRetencion(), 4);
		}
		if (notaCredito.getFacturador().getRimpe() != null && notaCredito.getFacturador().getRimpe() == 1) {
			writeElement(writer, "contribuyenteRimpe", "CONTRIBUYENTE RÉGIMEN RIMPE", 4);
		}
		if (notaCredito.getFacturador().getPopularRimpe() != null && notaCredito.getFacturador().getPopularRimpe() == 1) {
			writeElement(writer, "contribuyenteRimpe", "CONTRIBUYENTE NEGOCIO POPULAR - RÉGIMEN RIMPE", 4);
		}
		
		writer.writeCharacters("  ");
		writer.writeEndElement();
		writer.writeCharacters("\n");
	}
	
	private void writeTotalConImpuestos(XMLStreamWriter writer, NotaCredito notaCredito) throws Exception {
		writer.writeCharacters("    ");
		writer.writeStartElement("totalConImpuestos");
		writer.writeCharacters("\n");
		
		if (notaCredito.getSubcero() != null && notaCredito.getSubcero() > 0) {
			writeTotalImpuesto(writer, "2", "0", notaCredito.getSubcero(), 0.0);
		}
		if (notaCredito.getvIVA() != null && notaCredito.getvIVA() > 0) {
			writeTotalImpuesto(writer, "2", "4", notaCredito.getSubtotal(), notaCredito.getvIVA());
		}
		
		writer.writeCharacters("    ");
		writer.writeEndElement();
		writer.writeCharacters("\n");
	}
	
	private void writeTotalImpuesto(XMLStreamWriter writer, String codigo, String codigoPorcentaje, 
			Double baseImponible, Double valor) throws Exception {
		writer.writeCharacters("      ");
		writer.writeStartElement("totalImpuesto");
		writer.writeCharacters("\n");
		writeElement(writer, "codigo", codigo, 8);
		writeElement(writer, "codigoPorcentaje", codigoPorcentaje, 8);
		writeElement(writer, "baseImponible", formatDecimal(baseImponible), 8);
		writeElement(writer, "valor", formatDecimal(valor), 8);
		writer.writeCharacters("      ");
		writer.writeEndElement();
		writer.writeCharacters("\n");
	}
	
	private void writeDetalles(XMLStreamWriter writer, List<Object> detalles) throws Exception {
		writer.writeCharacters("  ");
		writer.writeStartElement("detalles");
		writer.writeCharacters("\n");

		for (Object obj : detalles) {
			DetalleNotaCredito d = (DetalleNotaCredito) obj;
			writer.writeCharacters("    ");
			writer.writeStartElement("detalle");
			writer.writeCharacters("\n");

			// Obtener código del producto si existe
			if (d.getProducto() != null) {
				try {
					@SuppressWarnings("unchecked")
					List<Object[]> prodRows = em.createQuery(
							"SELECT p.codigo, p.codigoAux FROM ProductoCobro p WHERE p.id = :id")
							.setParameter("id", d.getProducto())
							.setMaxResults(1)
							.getResultList();
					if (!prodRows.isEmpty()) {
						String cod    = prodRows.get(0)[0] != null ? (String) prodRows.get(0)[0] : "";
						String codAux = prodRows.get(0)[1] != null ? (String) prodRows.get(0)[1] : "";
						// NC usa esquema v1.0.0: codigoInterno / codigoAdicional
						// (Factura usa v1.1.0: codigoPrincipal / codigoAuxiliar)
						if (!cod.isEmpty())    writeElement(writer, "codigoInterno",   cod,    6);
						if (!codAux.isEmpty()) writeElement(writer, "codigoAdicional", codAux, 6);
					}
				} catch (Exception ignored) {}
			}

			writeElement(writer, "descripcion", nvl(d.getDescripcion(), ""), 6);
			writeElement(writer, "cantidad", formatDecimal(d.getCantidad()), 6);
			writeElement(writer, "precioUnitario", formatDecimal(d.getValor()), 6);
			writeElement(writer, "descuento", formatDecimal(nvlD(d.getDescuento())), 6);
			writeElement(writer, "precioTotalSinImpuesto", formatDecimal(d.getBaseImponible()), 6);

			// Impuestos del detalle
			writer.writeCharacters("      ");
			writer.writeStartElement("impuestos");
			writer.writeCharacters("\n");

			writer.writeCharacters("        ");
			writer.writeStartElement("impuesto");
			writer.writeCharacters("\n");
			writeElement(writer, "codigo", "2", 10); // IVA
			// VCN #11: el codigo sale del catalogo de tarifas (antes un porcentaje fuera del switch, p. ej. 12, 13 o 14, salia con codigo 0 y tarifa distinta).
			String codPorcIva = tarifaIvaService.codigoPorPorcentaje(d.getPorcentajeIVA());
			writeElement(writer, "codigoPorcentaje", codPorcIva, 10);
			writeElement(writer, "tarifa", d.getPorcentajeIVA() != null ? String.valueOf(d.getPorcentajeIVA()) : "0", 10);
			writeElement(writer, "baseImponible", formatDecimal(d.getBaseImponible()), 10);
			writeElement(writer, "valor", formatDecimal(nvlD(d.getValorIVA())), 10);
			writer.writeCharacters("        ");
			writer.writeEndElement(); // impuesto
			writer.writeCharacters("\n");

			writer.writeCharacters("      ");
			writer.writeEndElement(); // impuestos
			writer.writeCharacters("\n");

			writer.writeCharacters("    ");
			writer.writeEndElement(); // detalle
			writer.writeCharacters("\n");
		}

		writer.writeCharacters("  ");
		writer.writeEndElement(); // detalles
		writer.writeCharacters("\n");
	}
	
	private void writeInfoAdicional(XMLStreamWriter writer, NotaCredito notaCredito) throws Exception {
		writer.writeCharacters("  ");
		writer.writeStartElement("infoAdicional");
		writer.writeCharacters("\n");

		// Igual que el PHP de referencia:
		// Soporte[tel - mail] Contacto Cliente[tel - mail]
		// Facturador: getTelefono() / getMail()
		// Titular:    getTelefono() / getEmail()
		String telFcdr  = nvl(notaCredito.getFacturador().getTelefono(), "");
		String mailFcdr = nvl(notaCredito.getFacturador().getMail(), "");
		String telCmdr  = nvl(notaCredito.getTitular().getTelefono(), "");
		String mailCmdr = nvl(notaCredito.getTitular().getEmail(), "");
		String infoAd   = "Soporte[" + telFcdr + " - " + mailFcdr + "] "
				+ "Contacto Cliente[" + telCmdr + " - " + mailCmdr + "]";

		writer.writeCharacters("    ");
		writer.writeStartElement("campoAdicional");
		writer.writeAttribute("nombre", "Datos Adicionales");
		writer.writeCharacters(infoAd);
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
		writer.writeEndElement();
		writer.writeCharacters("\n");
	}

	private void writeElement(XMLStreamWriter writer, String name, String value, int indent) throws Exception {
		writer.writeCharacters("  ".repeat(indent / 2));
		writer.writeStartElement(name);
		writer.writeCharacters(value);
		writer.writeEndElement();
		writer.writeCharacters("\n");
	}
	
	private String nvl(String value, String defaultValue) {
		return value != null ? value : defaultValue;
	}

	// El asiento ya NO se anula cuando falla el abono a la factura: la NC está
	// autorizada por el SRI y su contabilidad es válida por sí sola. Sólo el
	// abono queda pendiente, y se completa volviendo a consultar el estado.

	/**
	 * Construye el fragmento de observación con el número del documento origen
	 * (el documento modificado por la nota de crédito) para incluirlo en la
	 * observación del asiento contable.
	 * Toma el número de NUMDOCMODIFICADO y, si viene vacío, el de la factura
	 * relacionada.
	 * @param notaCredito : Nota de crédito de la que se toma el documento origen
	 * @return : " | Doc. origen: XXX-XXX-XXXXXXXXX" o cadena vacía si no hay dato
	 */
	private String observacionDocumentoOrigen(NotaCredito notaCredito) {
		if (notaCredito == null) {
			return "";
		}
		String numeroOrigen = notaCredito.getNumDocModificado();
		if ((numeroOrigen == null || numeroOrigen.trim().isEmpty())
				&& notaCredito.getFactura() != null) {
			numeroOrigen = notaCredito.getFactura().getNumero();
		}
		if (numeroOrigen == null || numeroOrigen.trim().isEmpty()) {
			return "";
		}
		return " | Doc. origen: " + numeroOrigen.trim();
	}

	/*private Double nvl(Double value, Double defaultValue) {
		return value != null ? value : defaultValue;
	}*/
	
	private Double sumNulls(Double... values) {
		Double sum = 0.0;
		for (Double value : values) {
			if (value != null) {
				sum = sum + value;
			}
		}
		return sum;
	}
	
	private String formatDecimal(Double value) {
		if (value == null) {
			return "0.00";
		}
		// Locale.US garantiza punto decimal (.) en lugar de coma (,)
		// El SRI exige formato XML estándar: 200.00 NO 200,00
		return String.format(java.util.Locale.US, "%.2f", value);
	}
	
	@Override
	public String autorizarNotaCredito(Long idFacturador, Long ambiente, Long conectaSRI, String clave,
			Long codigoNotaCredito, String xml, String destinatario, String pathLogo) throws Throwable {
		com.saa.model.cxc.NotaCredito aAutorizar = codigoNotaCredito != null ? em.find(com.saa.model.cxc.NotaCredito.class, codigoNotaCredito) : null;
		if (aAutorizar != null) {
			com.saa.ejb.cxc.util.ComprobanteAnulado.exigirNoAnulado(aAutorizar.getEstado(), aAutorizar.getEstadoEmision(), "la nota de crédito");
		}

		System.out.println("=== autorizarNotaCredito | clave: " + clave + " | facturador: " + idFacturador
				+ " | ambiente: " + ambiente + " | conectaSRI: " + conectaSRI + " ===");
		
		String respuesta = "";
		String baseUploadDir = getBaseUploadDirectory();
		String resourcesPath = baseUploadDir + "resources/" + idFacturador;
		
		try {
			// 1. Grabar XML firmado TAL CUAL viene (NO modificar nada post-firma)
			Path pathFirmado = Paths.get(resourcesPath + "/ntcr/f/" + clave + ".xml");
			Files.createDirectories(pathFirmado.getParent());
			Files.write(pathFirmado, xml.getBytes("UTF-8"));
			System.out.println("✓ XML firmado guardado en: " + pathFirmado);
			
			// 2. Insertar path firmado en tabla ptnc (alterno=3)
			PathNotaCredito pathF = new PathNotaCredito();
			NotaCredito notaCredito = notaCreditoDaoService.selectById(codigoNotaCredito, NombreEntidadesCobro.NOTA_CREDITO);
			pathF.setNotaCredito(notaCredito);
			pathF.setPath("resources/" + idFacturador + "/ntcr/f/" + clave + ".xml");
			pathF.setAlterno(3L);
			pathNotaCreditoDaoService.save(pathF, null);
			
			// 3. Actualizar estado a FIRMADA (estado=3)
			notaCredito.setEstado(3L);
			notaCreditoDaoService.save(notaCredito, notaCredito.getId());
			System.out.println("✓ Estado NC actualizado a FIRMADA (3)");
			
			if (conectaSRI == 1) {
				String urlWS1 = ambiente == 1 
						? "https://celcer.sri.gob.ec/comprobantes-electronicos-ws/RecepcionComprobantesOffline?wsdl"
						: "https://cel.sri.gob.ec/comprobantes-electronicos-ws/RecepcionComprobantesOffline?wsdl";
				System.out.println(">>> WS1 Recepción URL: " + urlWS1);
				
				try {
					Path logWS1 = Paths.get(resourcesPath + "/ntcr/e/" + clave + ".txt");
					Files.createDirectories(logWS1.getParent());
					PrintWriter logWriter1 = new PrintWriter(new FileWriter(logWS1.toFile()));
					
					byte[] bytesXMLFirmado = Files.readAllBytes(pathFirmado);
					System.out.println(">>> Enviando XML al SRI (" + bytesXMLFirmado.length + " bytes)...");
					String estadoRecepcion = llamarRecepcionSRI(urlWS1, bytesXMLFirmado, logWriter1);
					System.out.println(">>> Estado WS1 Recepción: [" + estadoRecepcion + "]");
					
					logWriter1.close();
					
					Path pathEnviado = Paths.get(resourcesPath + "/ntcr/e/" + clave + ".xml");
					Files.write(pathEnviado, bytesXMLFirmado);
					
					PathNotaCredito pathE = new PathNotaCredito();
					pathE.setNotaCredito(notaCredito);
					pathE.setPath("resources/" + idFacturador + "/ntcr/e/" + clave + ".xml");
					pathE.setAlterno(4L);
					pathNotaCreditoDaoService.save(pathE, null);
					
					notaCredito.setEstado(4L);
					notaCreditoDaoService.save(notaCredito, notaCredito.getId());
					System.out.println("✓ Estado NC actualizado a ENVIADA (4)");
					
					if ("RECIBIDA".equals(estadoRecepcion)) {
						System.out.println(">>> Comprobante RECIBIDO por SRI. Esperando 2s para autorización...");
						Thread.sleep(2000);
						
						String urlWS2 = ambiente == 1
								? "https://celcer.sri.gob.ec/comprobantes-electronicos-ws/AutorizacionComprobantesOffline?wsdl"
								: "https://cel.sri.gob.ec/comprobantes-electronicos-ws/AutorizacionComprobantesOffline?wsdl";
						System.out.println(">>> WS2 Autorización URL: " + urlWS2);
						
						try {
							ResultadoAutorizacion resultado = llamarAutorizacionConReintentos(urlWS2, clave);
							
							System.out.println(">>> Respuesta WS2 Autorización:");
							System.out.println("    estado              = [" + resultado.estado + "]");
							System.out.println("    numeroAutorizacion  = [" + resultado.numeroAutorizacion + "]");
							System.out.println("    fechaAutorizacion   = [" + resultado.fechaAutorizacion + "]");
							System.out.println("    mensajeId           = [" + resultado.mensajeId + "]");
							System.out.println("    mensaje             = [" + resultado.mensaje + "]");
							System.out.println("    informacionAdicional= [" + resultado.informacionAdicional + "]");
							System.out.println("    respuestaCompleta   = " + resultado.respuestaCompleta);
							
							if ("AUTORIZADO".equals(resultado.estado)) {
								System.out.println("✓ NC AUTORIZADA por el SRI. Num.Autorización: " + resultado.numeroAutorizacion);
								Path logWS2A = Paths.get(resourcesPath + "/ntcr/a/" + clave + ".txt");
								Files.createDirectories(logWS2A.getParent());
								PrintWriter logWriter2 = new PrintWriter(new FileWriter(logWS2A.toFile()));
								logWriter2.println("Respuesta WS2: " + resultado.respuestaCompleta);
								logWriter2.close();
								
								Path pathAutorizado = Paths.get(resourcesPath + "/ntcr/a/" + clave + ".xml");
								Files.write(pathAutorizado, resultado.comprobanteXML.getBytes("UTF-8"));
								
								PathNotaCredito pathA = new PathNotaCredito();
								pathA.setNotaCredito(notaCredito);
								pathA.setPath("resources/" + idFacturador + "/ntcr/a/" + clave + ".xml");
								pathA.setAlterno(5L);
								pathNotaCreditoDaoService.save(pathA, null);
								
								notaCredito.setEstado(5L);
								notaCredito.setEstadoEmision(1L);
								notaCredito.setAutorizacion(resultado.numeroAutorizacion);
								notaCredito.setFechaAutorizacion(parseFechaAutorizacion(resultado.fechaAutorizacion));
								notaCreditoDaoService.save(notaCredito, notaCredito.getId());
								
								respuesta = resultado.estado;

								// flush para que reporteService (REQUIRES_NEW) vea los datos
								try { em.flush(); } catch (Exception flushEx) {
									System.err.println("⚠ flush antes de PDF NC: " + flushEx.getMessage());
								}
								// 5. Generar PDF (RIDE Nota de Crédito)
								byte[] pdfBytesParaEmail = null;
								try {
									byte[] pdfBytes = generarPDFNotaCredito(notaCredito, idFacturador, clave, pathLogo, ambiente);
									if (pdfBytes != null && pdfBytes.length > 0) {
										Path pathPdf = Paths.get(resourcesPath + "/ntcr/a/" + clave + ".pdf");
										Files.write(pathPdf, pdfBytes);
										PathNotaCredito pathPdfRec = new PathNotaCredito();
										pathPdfRec.setNotaCredito(notaCredito);
										pathPdfRec.setPath("resources/" + idFacturador + "/ntcr/a/" + clave + ".pdf");
										pathPdfRec.setAlterno(7L);
										pathNotaCreditoDaoService.save(pathPdfRec, null);
										pdfBytesParaEmail = pdfBytes;
										System.out.println("✓ PDF RIDE NC generado: " + pathPdf);
									}
								} catch (Exception pdfEx) {
									System.err.println("⚠ Error generando PDF NC (no crítico): " + pdfEx.getMessage());
									pdfEx.printStackTrace();
								}

								// 6. Enviar correo electrónico
								try {
									String emailDest = destinatario;
									if ((emailDest == null || emailDest.trim().isEmpty())
											&& notaCredito.getTitular() != null) {
										emailDest = notaCredito.getTitular().getEmail();
									}
									String razonSocialEmisor = notaCredito.getFacturador() != null
											? nvl(notaCredito.getFacturador().getRazonSocial(),
												  nvl(notaCredito.getFacturador().getNombre(), "")) : "";
									if (emailDest != null && !emailDest.trim().isEmpty()) {
										emailFacturaService.enviarFacturaAutorizada(
												emailDest,
												nvl(notaCredito.getNumero(), clave),
												clave,
												razonSocialEmisor,
												"Nota de Crédito",
												resultado.comprobanteXML,
												pdfBytesParaEmail);
										System.out.println("✓ Email NC enviado a: " + emailDest);
									}
								} catch (Exception mailEx) {
									System.err.println("⚠ Error enviando email NC (no crítico): " + mailEx.getMessage());
									mailEx.printStackTrace();
								}
								
								if (ambiente == 2) {
									String sqlUpdate = "UPDATE Facturador f SET f.docEmitidos = COALESCE(f.docEmitidos, 0) + 1 WHERE f.id = :idFacturador";
									Query updateQuery = em.createQuery(sqlUpdate);
									updateQuery.setParameter("idFacturador", idFacturador);
									updateQuery.executeUpdate();
								}
								
							} else {
								// NO AUTORIZADO — loguear TODO para diagnóstico
								System.err.println("✗ NC NO AUTORIZADA por el SRI.");
								System.err.println("    estado              = [" + resultado.estado + "]");
								System.err.println("    mensajeId           = [" + resultado.mensajeId + "]");
								System.err.println("    mensaje             = [" + resultado.mensaje + "]");
								System.err.println("    informacionAdicional= [" + resultado.informacionAdicional + "]");
								System.err.println("    respuestaCompleta   = " + resultado.respuestaCompleta);

								Path logWS2N = Paths.get(resourcesPath + "/ntcr/n/" + clave + ".txt");
								Files.createDirectories(logWS2N.getParent());
								PrintWriter logWriter2N = new PrintWriter(new FileWriter(logWS2N.toFile()));
								logWriter2N.println("=== RESPUESTA NO AUTORIZADO ===");
								logWriter2N.println("estado              = " + resultado.estado);
								logWriter2N.println("mensajeId           = " + resultado.mensajeId);
								logWriter2N.println("mensaje             = " + resultado.mensaje);
								logWriter2N.println("informacionAdicional= " + resultado.informacionAdicional);
								logWriter2N.println("respuestaCompleta   = " + resultado.respuestaCompleta);
								logWriter2N.close();
								
								if (resultado.comprobanteXML != null) {
									Path pathNoAutorizado = Paths.get(resourcesPath + "/ntcr/n/" + clave + ".xml");
									Files.write(pathNoAutorizado, resultado.comprobanteXML.getBytes("UTF-8"));
									
									PathNotaCredito pathN = new PathNotaCredito();
									pathN.setNotaCredito(notaCredito);
									pathN.setPath("resources/" + idFacturador + "/ntcr/n/" + clave + ".xml");
									pathN.setAlterno(6L);
									pathNotaCreditoDaoService.save(pathN, null);
								}
								
								if (!com.saa.ejb.cxc.util.EstadoSri.esPendiente(resultado.estado)) { // Lote 12 (VCN #8): una respuesta intermedia no es un rechazo; queda en 4 y se completa con la consulta

									notaCredito.setEstado(6L);
									notaCredito.setEstadoEmision(2L);
								}
								notaCreditoDaoService.save(notaCredito, notaCredito.getId());
								
								respuesta = "NO_AUTORIZADO"
										+ " | Estado: " + nvl(resultado.estado, "")
										+ " | Id: "     + nvl(resultado.mensajeId, "")
										+ " | Mensaje: " + nvl(resultado.mensaje, "")
										+ " | Info: "   + nvl(resultado.informacionAdicional, "");
								System.err.println(">>> Respuesta completa para frontend: " + respuesta);
							}
							
						} catch (Exception e) {
							System.err.println("✗ ERROR en llamada WS2 autorización: " + e.getMessage());
							e.printStackTrace();
							Path logWS2Error = Paths.get(resourcesPath + "/ntcr/n/" + clave + ".txt");
							Files.createDirectories(logWS2Error.getParent());
							PrintWriter logWriter2E = new PrintWriter(new FileWriter(logWS2Error.toFile()));
							logWriter2E.println("Error al llamar SRI_2: " + e.getMessage());
							e.printStackTrace(logWriter2E);
							logWriter2E.close();
							
							Files.copy(pathFirmado, Paths.get(resourcesPath + "/ntcr/n/" + clave + ".xml"));
							
							// Lote 12 (VCN #8): un error de red no es un rechazo del SRI; el comprobante queda como esta (pendiente) y se completa con la consulta de estado.
							notaCreditoDaoService.save(notaCredito, notaCredito.getId());
							
							respuesta = "Error al llamar SRI_2: " + e.getMessage();
						}
						
					} else {
						// WS1 devolvió algo distinto a RECIBIDA
						System.err.println("⚠ WS1 devolvió estado no esperado: [" + estadoRecepcion + "]");
						respuesta = "Estado WS1: " + estadoRecepcion;
						
						if (estadoRecepcion != null && estadoRecepcion.contains("CLAVE ACCESO REGISTRADA")) {
							// Lote 12 (VCN #8): no se marca autorizada con una fecha inventada; la autorizacion real se obtiene consultando el estado.
							System.out.println(">>> Clave ya registrada en el SRI: se completa la autorizacion con la consulta de estado.");
							respuesta = "Clave de acceso ya registrada en el SRI: consulte el estado para completar la autorizacion.";
						}
					}
					
				} catch (Exception e) {
					System.err.println("✗ ERROR en llamada WS1 recepción: " + e.getMessage());
					e.printStackTrace();
					respuesta = "Error al llamar SRI_1: " + e.getMessage();
				}
				
			} else {
				System.out.println("ℹ conectaSRI=0 — NC generada pero NO enviada al SRI");
				respuesta = "Nota de Credito Generada pero no enviada";
			}
			
		} catch (Exception e) {
			e.printStackTrace();
			throw new IncomeException("Error en autorizarNotaCredito: " + e.getMessage());
		}
		
		return respuesta;
	}
	
	/**
	 * Orquesta el proceso completo SIN transacción propia (NOT_SUPPORTED).
	 * <p>
	 * El envío al SRI es irreversible, así que la emisión se confirma en su
	 * propia transacción y las etapas posteriores (asiento contable, abono a la
	 * factura) corren aparte: un fallo tardío NUNCA puede reversar una nota de
	 * crédito ya autorizada por el SRI. Si falla el abono, sólo ese cruce queda
	 * pendiente.
	 */
	@Override
	@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
	public java.util.Map<String, Object> procesarNotaCreditoCompleta(NotaCredito notaCredito,
			java.util.List<com.saa.model.cxc.DetalleNotaCredito> detalles,
			Long ambiente, Long conectaSRI, String destinatario, String pathLogo) throws Throwable {
		java.util.Map<String, Object> yaExiste = com.saa.ejb.cxc.util.EmisionNueva.rechazoSiTieneId(notaCredito.getId(), "la nota de crédito");
		if (yaExiste != null) {
			return yaExiste;
		}


		System.out.println("=== INICIO procesarNotaCreditoCompleta ===");
		// U-3: lo primero, el usuario del documento existe; sin usuario válido no se emite ni se contabiliza nada.
		usuarioValidacionService.validar(notaCredito.getUsuario());

		// ── Emisión ante el SRI, en UNA transacción propia ────────────────────
		java.util.Map<String, Object> resultado = self().emitirNotaCreditoAnteSRI(
				notaCredito, detalles, ambiente, conectaSRI, destinatario, pathLogo);

		if (!Boolean.TRUE.equals(resultado.get("emitida"))) {
			// No se autorizó: el mapa ya trae etapa, estado y mensaje.
			return resultado;
		}

		Long idNotaCredito = (Long) resultado.get("idNotaCredito");

		// ── PASO 5: Generar asiento contable (transacción propia) ─────────────
		boolean asientoOk = false;
		System.out.println("PASO 5: Generando asiento contable para Nota de Crédito...");
		try {
			java.util.Map<String, Object> resAsiento = self().generarContabilidadNotaCredito(idNotaCredito);
			if (Boolean.TRUE.equals(resAsiento.get("aplica"))) {
				asientoOk = true;
				resultado.put("asiento", resAsiento.get("numeroAlterno"));
				resultado.put("idAsiento", resAsiento.get("idAsiento"));
			}
		} catch (Throwable e) {
			resultado.put("contabilidadPendiente", true);
			resultado.put("advertenciaAsiento",
					"Nota de Crédito autorizada pero ocurrió un error al generar el asiento contable: "
					+ e.getMessage() + ". Genere el asiento manualmente desde Contabilidad.");
			System.err.println("⚠ Error en asiento contable de Nota de Crédito: " + e.getMessage());
			e.printStackTrace();
		}

		// ── PASO 5.1: Abono a la factura afectada (transacción propia) ────────
		// Si falla, SÓLO el abono queda pendiente: ni la NC ni el asiento se tocan.
		if (asientoOk) {
			System.out.println("PASO 5.1: Registrando el abono a la factura...");
			try {
				java.util.Map<String, Object> resAplicacion = self().aplicarPagoNotaCredito(idNotaCredito);
				resultado.put("aplicacionPago", resAplicacion.get("idAplicacion"));
			} catch (Throwable e) {
				resultado.put("cruceFacturaPendiente", true);
				resultado.put("advertenciaAplicacion",
						"Nota de Crédito autorizada y contabilizada, pero no se pudo registrar el abono "
						+ "a la factura: " + e.getMessage() + ". El abono queda PENDIENTE.");
				System.err.println("⚠ Error al registrar el abono a la factura: " + e.getMessage());
				e.printStackTrace();
			}
		}

		boolean hayPendientes = Boolean.TRUE.equals(resultado.get("contabilidadPendiente"))
				|| Boolean.TRUE.equals(resultado.get("cruceFacturaPendiente"));
		resultado.put("exito", true);
		resultado.put("etapa", hayPendientes ? "COMPLETADO_CON_PENDIENTES" : "COMPLETADO");
		resultado.put("mensaje", hayPendientes
				? "Nota de crédito autorizada por el SRI, pero quedaron etapas pendientes. Revise las advertencias."
				: "Nota de crédito procesada completamente");
		System.out.println("=== FIN procesarNotaCreditoCompleta"
				+ (hayPendientes ? " (CON PENDIENTES)" : " - EXITOSO") + " ===");
		return resultado;
	}

	/**
	 * Emite la nota de crédito ante el SRI en UNA transacción propia
	 * (REQUIRES_NEW): valida cuentas, prepara campos, genera y firma el XML,
	 * envía a recepción y —sólo si el SRI la acepta— graba el documento y
	 * persiste el resultado de la autorización.
	 * @return : Mapa con clave, idNotaCredito y emitida=true si el SRI la autorizó
	 */
	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
	public java.util.Map<String, Object> emitirNotaCreditoAnteSRI(NotaCredito notaCredito,
			java.util.List<com.saa.model.cxc.DetalleNotaCredito> detalles,
			Long ambiente, Long conectaSRI, String destinatario, String pathLogo) throws Throwable {
		java.util.Map<String, Object> yaExiste = com.saa.ejb.cxc.util.EmisionNueva.rechazoSiTieneId(notaCredito.getId(), "la nota de crédito");
		if (yaExiste != null) {
			return yaExiste;
		}


		System.out.println("=== emitirNotaCreditoAnteSRI (BD tras RECIBIDA) ===");
		java.util.Map<String, Object> resultado = new java.util.HashMap<>();
		resultado.put("exito", false);

		try {
			if (ambiente == null)   ambiente   = 1L;
			if (conectaSRI == null) conectaSRI = 1L;
			if (pathLogo == null)   pathLogo   = "resources/logos/logo_aso.png";

			// ── PASO 0: Validar configuración contable ANTES de grabar ─────────
			if (notaCredito.getFacturador() != null
					&& com.saa.ejb.cxc.util.GeneraConta.asienta(notaCredito.getFacturador())) {

				if (notaCredito.getFacturador().getEmpresa() == null) {
					resultado.put("exito", false);
					resultado.put("etapa", "VALIDACION_CONTABLE");
					resultado.put("mensaje", "El facturador tiene habilitada la generación contable "
							+ "pero no tiene empresa contable configurada. "
							+ "Configure el campo EMPRESA en el facturador.");
					return resultado;
				}

				Long idEmpresaVal = notaCredito.getFacturador().getEmpresa().getCodigo();
				System.out.println("PASO 0: Validando cuentas contables para NC, empresa " + idEmpresaVal + "...");

				java.util.List<String> erroresContables = asientoContableService.validarCuentasContablesNC(
						notaCredito.getTitular(), detalles, idEmpresaVal);

				if (!erroresContables.isEmpty()) {
					resultado.put("exito", false);
					resultado.put("etapa", "VALIDACION_CONTABLE");
					resultado.put("mensaje", "No se puede emitir la nota de crédito: faltan cuentas contables. "
							+ "Corrija los siguientes problemas antes de continuar:");
					resultado.put("erroresContables", erroresContables);
					StringBuilder sb = new StringBuilder("Faltan cuentas contables configuradas:\n");
					for (int i = 0; i < erroresContables.size(); i++) {
						sb.append("  ").append(i + 1).append(". ").append(erroresContables.get(i)).append("\n");
					}
					resultado.put("error", sb.toString());
					System.err.println("✗ Validación contable NC fallida:\n" + sb);
					return resultado;
				}
				System.out.println("✓ Validación contable NC OK.");
			}

			// ── PASO 1: Preparar campos en MEMORIA (sin guardar en BD) ──────────
			System.out.println("PASO 1: Preparando campos de la nota de crédito en memoria...");
			if (notaCredito.getEstado() == null) notaCredito.setEstado(Long.valueOf(Estado.ACTIVO));
			if (notaCredito.getPtoEmision() == null || notaCredito.getPtoEmision().getId() == null) {
				resultado.put("etapa", "VALIDACION"); resultado.put("mensaje", "Debe especificar un punto de emisión.");
				return resultado;
			}
			if (notaCredito.getFacturador() == null || notaCredito.getFacturador().getId() == null) {
				resultado.put("etapa", "VALIDACION"); resultado.put("mensaje", "Debe especificar un facturador.");
				return resultado;
			}
			if (notaCredito.getTitular() == null || notaCredito.getTitular().getCodigo() == null) {
				resultado.put("etapa", "VALIDACION"); resultado.put("mensaje", "Debe especificar un titular.");
				return resultado;
			}

			String tipoComprobante = "04";
			String tipoEmision = "1";
			com.saa.model.cxc.Facturador facturadorDB = em.find(com.saa.model.cxc.Facturador.class, notaCredito.getFacturador().getId());
			Long ambienteFacturador;
			if (facturadorDB != null && facturadorDB.getAmbiente() != null) {
				ambienteFacturador = facturadorDB.getAmbiente();
			} else {
				ambienteFacturador = notaCredito.getAmbiente() != null ? notaCredito.getAmbiente() : 1L;
			}
			notaCredito.setAmbiente(ambienteFacturador);
			ambiente = ambienteFacturador;
			System.out.println(">>> AMBIENTE: " + ambiente + (ambiente == 2L ? " (PRODUCCIÓN)" : " (PRUEBAS)") + " | CONECTA_SRI: " + conectaSRI);

			try {
				String secuencial = obtenerSecuencial(notaCredito.getPtoEmision().getId(), tipoComprobante);
				notaCredito.setSecuencial(secuencial);
				String numero = notaCredito.getNumEstablecimiento() + "-" + notaCredito.getNumPtoEmision() + "-" + secuencial;
				notaCredito.setNumero(numero);
				String clave = generarClaveAcceso(notaCredito, tipoComprobante, ambienteFacturador, tipoEmision, secuencial);
				notaCredito.setClave(clave);
				notaCredito.setTipoComprobante(tipoComprobante);
				if (notaCredito.getEstadoEmision() == null) notaCredito.setEstadoEmision(1L);
				System.out.println("✓ Campos preparados en memoria. Clave: " + clave + " | Número: " + numero);
			} catch (Exception e) {
				resultado.put("etapa", "PREPARACION_CAMPOS");
				resultado.put("mensaje", "Error al preparar campos de la nota de crédito: " + e.getMessage());
				resultado.put("error", e.getMessage());
				return resultado;
			}

			String clave = notaCredito.getClave();
			if (clave == null || clave.isEmpty()) throw new Exception("La nota de crédito no tiene clave de acceso");
			Long idFacturador = notaCredito.getFacturador().getId();
			if (destinatario == null && notaCredito.getTitular() != null)
				destinatario = notaCredito.getTitular().getEmail();
			resultado.put("claveAcceso", clave);

			// ── PASO 2-3: Generar y firmar XML con datos en memoria ─────────────
			String xmlFirmado;
			try {
				System.out.println("PASO 2: Generando XML en memoria...");
				String dirEstablecimiento = "";
				try {
					String sqlEstab = "SELECT e.direccion FROM PuntoEmision pe JOIN pe.establecimiento e WHERE pe.id = :ptoEmisionId";
					dirEstablecimiento = (String) em.createQuery(sqlEstab)
							.setParameter("ptoEmisionId", notaCredito.getPtoEmision().getId())
							.getSingleResult();
				} catch (Exception e) {
					System.err.println("⚠ No se pudo obtener dirección del establecimiento: " + e.getMessage());
				}
				String xmlContent = generarXMLContentNotaCredito(notaCredito, dirEstablecimiento,
						new java.util.ArrayList<>(detalles != null ? detalles : java.util.Collections.emptyList()), ambiente);
				String pathRelativo = "resources/" + idFacturador + "/ntcr/g/" + clave + ".xml";
				String pathAbsoluto = getBaseUploadDirectory() + pathRelativo;
				Path path = Paths.get(pathAbsoluto);
				Files.createDirectories(path.getParent());
				Files.write(path, xmlContent.getBytes("UTF-8"));
				System.out.println("PASO 3: Firmando XML...");
				xmlFirmado = signatureService.firmarXMLFacturador(xmlContent, idFacturador);
				System.out.println("✓ XML generado y firmado.");
			} catch (Exception e) {
				resultado.put("etapa", "GENERACION_XML");
				resultado.put("mensaje", "Error al generar o firmar el XML de la nota de crédito: " + e.getMessage());
				resultado.put("error", e.getMessage());
				return resultado;
			}

			// ── PASO 4a: Enviar al SRI (WS1 - Recepción) ───────────────────────
			System.out.println("PASO 4a: Enviando XML al SRI (WS1 - Recepción)...");
			String estadoRecepcion = "NO_ENVIADO";
			if (conectaSRI == 1) {
				String baseUploadDir = getBaseUploadDirectory();
				String resourcesPath = baseUploadDir + "resources/" + idFacturador;
				try {
					Path pathFirmado = Paths.get(resourcesPath + "/ntcr/f/" + clave + ".xml");
					Files.createDirectories(pathFirmado.getParent());
					Files.write(pathFirmado, xmlFirmado.getBytes("UTF-8"));
					String urlWS1 = ambiente == 1
							? "https://celcer.sri.gob.ec/comprobantes-electronicos-ws/RecepcionComprobantesOffline?wsdl"
							: "https://cel.sri.gob.ec/comprobantes-electronicos-ws/RecepcionComprobantesOffline?wsdl";
					Path logWS1 = Paths.get(resourcesPath + "/ntcr/e/" + clave + ".txt");
					Files.createDirectories(logWS1.getParent());
					PrintWriter logWriter1 = new PrintWriter(new FileWriter(logWS1.toFile()));
					byte[] bytesXMLFirmado = Files.readAllBytes(pathFirmado);
					estadoRecepcion = llamarRecepcionSRI(urlWS1, bytesXMLFirmado, logWriter1);
					logWriter1.close();
					System.out.println(">>> Estado WS1 Recepción: [" + estadoRecepcion + "]");
				} catch (Exception e) {
					resultado.put("etapa", "WS1_RECEPCION");
					resultado.put("mensaje", "Error al comunicarse con el SRI (WS1): " + e.getMessage());
					resultado.put("error", e.getMessage());
					return resultado;
				}
			} else {
				estadoRecepcion = "RECIBIDA";
				System.out.println("ℹ conectaSRI=0 — simulando RECIBIDA para guardar en BD.");
			}

			if (!"RECIBIDA".equals(estadoRecepcion)
					&& !(estadoRecepcion != null && estadoRecepcion.contains("CLAVE ACCESO REGISTRADA"))) {
				resultado.put("etapa", "WS1_RECEPCION");
				resultado.put("exito", false);
				resultado.put("estado", estadoRecepcion);
				resultado.put("mensaje", "El SRI no aceptó el comprobante. Estado WS1: " + estadoRecepcion);
				return resultado;
			}

			// ── PASO 4b: WS1=RECIBIDA → Guardar en BD ───────────────────────────
			System.out.println("PASO 4b: SRI respondió RECIBIDA. Guardando nota de crédito en base de datos...");
			try {
				notaCredito = notaCreditoDaoService.save(notaCredito, null);
			} catch (Exception e) {
				resultado.put("etapa", "GRABADO_NC");
				resultado.put("mensaje", "Error al grabar la nota de crédito: " + e.getMessage());
				resultado.put("error", e.getMessage());
				return resultado;
			}
			resultado.put("notaCredito", notaCredito);
			resultado.put("idNotaCredito", notaCredito.getId());
			System.out.println("✓ Nota de crédito grabada ID: " + notaCredito.getId() + " | Clave: " + notaCredito.getClave());

			// Guardar detalles
			if (detalles != null && !detalles.isEmpty()) {
				try {
					for (com.saa.model.cxc.DetalleNotaCredito detalle : detalles) {
						detalle.setNotaCredito(notaCredito);
						if (detalle.getEstado() == null) detalle.setEstado(Long.valueOf(Estado.ACTIVO));
						em.persist(detalle);
					}
					em.flush();
					System.out.println("✓ Detalles guardados.");
				} catch (Exception e) {
					resultado.put("etapa", "GRABADO_DETALLES");
					resultado.put("mensaje", "Error al grabar los detalles: " + e.getMessage());
					resultado.put("error", e.getMessage());
					return resultado;
				}
			}

			// Registrar paths y estado FIRMADA/ENVIADA en BD
			try {
				String baseUploadDir = getBaseUploadDirectory();
				String resourcesPath = baseUploadDir + "resources/" + idFacturador;
				PathNotaCredito pathF = new PathNotaCredito();
				pathF.setNotaCredito(notaCredito);
				pathF.setPath("resources/" + idFacturador + "/ntcr/f/" + clave + ".xml");
				pathF.setAlterno(3L);
				pathNotaCreditoDaoService.save(pathF, null);
				notaCredito.setEstado(3L);
				notaCreditoDaoService.save(notaCredito, notaCredito.getId());
				if (conectaSRI == 1) {
					Path pathEnviado = Paths.get(resourcesPath + "/ntcr/e/" + clave + ".xml");
					byte[] bytesXMLFirmado = Files.readAllBytes(Paths.get(resourcesPath + "/ntcr/f/" + clave + ".xml"));
					Files.write(pathEnviado, bytesXMLFirmado);
					PathNotaCredito pathE = new PathNotaCredito();
					pathE.setNotaCredito(notaCredito);
					pathE.setPath("resources/" + idFacturador + "/ntcr/e/" + clave + ".xml");
					pathE.setAlterno(4L);
					pathNotaCreditoDaoService.save(pathE, null);
					notaCredito.setEstado(4L);
					notaCreditoDaoService.save(notaCredito, notaCredito.getId());
				}
			} catch (Exception e) {
				System.err.println("⚠ Error registrando paths (no crítico): " + e.getMessage());
			}

			// Lote 12 (VCN #8): CLAVE ACCESO REGISTRADA ya no se marca autorizada con una fecha inventada; sigue al WS2 normal y toma la autorizacion y la fecha reales.

			// ── PASO 4d: WS2 - Autorización ─────────────────────────────────────
			System.out.println("PASO 4d: Consultando autorización al SRI (WS2)...");
			Thread.sleep(2000);
			String resultadoAutorizacion = "";
			boolean autorizada = false;
			if (conectaSRI == 1) {
				try {
					String baseUploadDir = getBaseUploadDirectory();
					String resourcesPath = baseUploadDir + "resources/" + idFacturador;
					String urlWS2 = ambiente == 1
							? "https://celcer.sri.gob.ec/comprobantes-electronicos-ws/AutorizacionComprobantesOffline?wsdl"
							: "https://cel.sri.gob.ec/comprobantes-electronicos-ws/AutorizacionComprobantesOffline?wsdl";
					ResultadoAutorizacion ra = llamarAutorizacionConReintentos(urlWS2, clave);
					System.out.println(">>> Estado WS2: [" + ra.estado + "]");

					if ("AUTORIZADO".equals(ra.estado)) {
						Path logWS2A = Paths.get(resourcesPath + "/ntcr/a/" + clave + ".txt");
						Files.createDirectories(logWS2A.getParent());
						PrintWriter logWriter2 = new PrintWriter(new FileWriter(logWS2A.toFile()));
						logWriter2.println("Respuesta WS2: " + ra.respuestaCompleta);
						logWriter2.close();
						Path pathAutorizado = Paths.get(resourcesPath + "/ntcr/a/" + clave + ".xml");
						Files.write(pathAutorizado, ra.comprobanteXML.getBytes("UTF-8"));
						PathNotaCredito pathA = new PathNotaCredito();
						pathA.setNotaCredito(notaCredito);
						pathA.setPath("resources/" + idFacturador + "/ntcr/a/" + clave + ".xml");
						pathA.setAlterno(5L);
						pathNotaCreditoDaoService.save(pathA, null);
						notaCredito.setEstado(5L);
						notaCredito.setEstadoEmision(1L);
						notaCredito.setAutorizacion(ra.numeroAutorizacion);
						notaCredito.setFechaAutorizacion(parseFechaAutorizacion(ra.fechaAutorizacion));
						notaCreditoDaoService.save(notaCredito, notaCredito.getId());
						resultadoAutorizacion = ra.estado;
						autorizada = true;
						// flush para que reporteService (REQUIRES_NEW) vea los datos
						try { em.flush(); } catch (Exception flushEx) {
							System.err.println("⚠ flush antes de PDF NC: " + flushEx.getMessage());
						}
						// Generar PDF
						try {
							byte[] pdfBytes = generarPDFNotaCredito(notaCredito, idFacturador, clave, pathLogo, ambiente);
							if (pdfBytes != null && pdfBytes.length > 0) {
								Path pathPdf = Paths.get(resourcesPath + "/ntcr/a/" + clave + ".pdf");
								Files.write(pathPdf, pdfBytes);
								PathNotaCredito pathPdfRec = new PathNotaCredito();
								pathPdfRec.setNotaCredito(notaCredito);
								pathPdfRec.setPath("resources/" + idFacturador + "/ntcr/a/" + clave + ".pdf");
								pathPdfRec.setAlterno(7L);
								pathNotaCreditoDaoService.save(pathPdfRec, null);
								System.out.println("✓ PDF RIDE NC generado.");
							}
						} catch (Exception pdfEx) {
							System.err.println("⚠ Error generando PDF NC (no crítico): " + pdfEx.getMessage());
						}
						if (ambiente == 2) {
							em.createQuery("UPDATE Facturador f SET f.docEmitidos = COALESCE(f.docEmitidos,0)+1 WHERE f.id = :id")
								.setParameter("id", idFacturador).executeUpdate();
						}
					} else {
						Path logWS2N = Paths.get(resourcesPath + "/ntcr/n/" + clave + ".txt");
						Files.createDirectories(logWS2N.getParent());
						PrintWriter logWriter2N = new PrintWriter(new FileWriter(logWS2N.toFile()));
						logWriter2N.println("Respuesta WS2: " + ra.respuestaCompleta);
						logWriter2N.close();
						if (ra.comprobanteXML != null) {
							Files.write(Paths.get(resourcesPath + "/ntcr/n/" + clave + ".xml"), ra.comprobanteXML.getBytes("UTF-8"));
							PathNotaCredito pathN = new PathNotaCredito();
							pathN.setNotaCredito(notaCredito);
							pathN.setPath("resources/" + idFacturador + "/ntcr/n/" + clave + ".xml");
							pathN.setAlterno(6L);
							pathNotaCreditoDaoService.save(pathN, null);
						}
						if (!com.saa.ejb.cxc.util.EstadoSri.esPendiente(ra.estado)) { // Lote 12 (VCN #8): una respuesta intermedia no es un rechazo; queda en 4 y se completa con la consulta
							notaCredito.setEstado(6L);
							notaCredito.setEstadoEmision(2L);
						}
						notaCreditoDaoService.save(notaCredito, notaCredito.getId());
						resultadoAutorizacion = (com.saa.ejb.cxc.util.EstadoSri.esPendiente(ra.estado) ? "PENDIENTE - " : "") + "Estado: " + ra.estado
								+ " Id: " + nvl(ra.mensajeId, "")
								+ " Mensaje: " + nvl(ra.mensaje, "")
								+ " / " + nvl(ra.informacionAdicional, "");
					}
				} catch (Exception e) {
					resultado.put("etapa", "WS2_AUTORIZACION");
					resultado.put("mensaje", "Error al consultar autorización al SRI (WS2): " + e.getMessage());
					resultado.put("error", e.getMessage());
					return resultado;
				}
			} else {
				autorizada = true;
				resultadoAutorizacion = "AUTORIZADO";
				notaCredito.setEstado(5L);
				notaCreditoDaoService.save(notaCredito, notaCredito.getId());
			}

			resultado.put("autorizacionMensaje", resultadoAutorizacion);

			if (!autorizada) {
				System.err.println("✗ NC no fue autorizada por el SRI.");
				resultado.put("exito", false);
				resultado.put("etapa", "WS2_AUTORIZACION");
				resultado.put("estado", resultadoAutorizacion != null && resultadoAutorizacion.startsWith("PENDIENTE") ? "PENDIENTE" : "NO_AUTORIZADO");
				resultado.put("mensaje", "La nota de crédito fue recibida por el SRI pero no fue autorizada. "
						+ "Respuesta del SRI: " + resultadoAutorizacion);
				return resultado;
			}

			System.out.println("✓ NC AUTORIZADA por el SRI.");

			// Emisión terminada: la NC está autorizada y confirmada en BD. El
			// asiento contable y el abono a la factura los ejecuta el
			// orquestador fuera de esta transacción.
			resultado.put("emitida",      true);
			resultado.put("estado",       "AUTORIZADO");
			resultado.put("ambiente",     ambiente);
			resultado.put("conectaSRI",   conectaSRI);
			resultado.put("destinatario", destinatario);

		} catch (Throwable e) {
			System.err.println("ERROR en emitirNotaCreditoAnteSRI: " + e.getMessage());
			e.printStackTrace();
			resultado.put("exito", false);
			resultado.put("mensaje", "ERROR");
			resultado.put("error", e.getMessage());
			sessionContext.setRollbackOnly();
			throw e;
		}

		return resultado;
	}

	/**
	 * Genera y vincula el asiento contable de una nota de crédito en
	 * transacción propia (REQUIRES_NEW). Idempotente: si ya tiene asiento no
	 * genera otro.
	 * @param idNotaCredito : Id de la nota de crédito ya autorizada
	 * @return : Mapa con aplica, generado, yaExistia, idAsiento, numeroAlterno
	 */
	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
	public java.util.Map<String, Object> generarContabilidadNotaCredito(Long idNotaCredito) throws Throwable {
		System.out.println("Ingresa al metodo generarContabilidadNotaCredito con id: " + idNotaCredito);

		java.util.Map<String, Object> resultado = new java.util.HashMap<>();
		resultado.put("generado", false);
		resultado.put("aplica", false);

		NotaCredito notaCredito = em.find(NotaCredito.class, idNotaCredito);
		if (notaCredito == null) {
			throw new IncomeException("Nota de Crédito con ID " + idNotaCredito + " no encontrada.");
		}
		if (notaCredito.getFacturador() == null
				|| notaCredito.getFacturador().getEmpresa() == null
				|| !com.saa.ejb.cxc.util.GeneraConta.asienta(notaCredito.getFacturador())) {
			System.out.println("ℹ El facturador no genera contabilidad: se omite el asiento.");
			return resultado;
		}
		resultado.put("aplica", true);

		if (notaCredito.getAsiento() != null) {
			resultado.put("yaExistia", true);
			resultado.put("idAsiento", notaCredito.getAsiento().getCodigo());
			resultado.put("numeroAlterno", notaCredito.getAsiento().getNumeroAlterno());
			System.out.println("ℹ La NC ya tiene asiento: " + notaCredito.getAsiento().getNumeroAlterno());
			return resultado;
		}

		// Etapa atómica: se marca el rollback a mano porque IncomeException es
		// una application exception y por sí sola no reversaría esta transacción.
		try {
			Long idEmpresa = notaCredito.getFacturador().getEmpresa().getCodigo();
			java.time.LocalDate fechaAsiento = notaCredito.getFecha() != null
					? notaCredito.getFecha().toLocalDate() : java.time.LocalDate.now();
			String obsAsiento = "Nota de Crédito N° " + nvl(notaCredito.getNumero(), notaCredito.getClave())
					+ observacionDocumentoOrigen(notaCredito)
					+ " | Cliente: " + (notaCredito.getTitular() != null ? com.saa.ejb.cxc.util.NombreTitular.de(notaCredito.getTitular()) : "")
					+ " | " + nvl(notaCredito.getObservacion(), "");
			String usuarioAsiento = usuarioValidacionService.validar(notaCredito.getUsuario());

			com.saa.model.cnt.Asiento asientoGenerado =
					asientoContableService.generarAsientoNotaCredito(
							notaCredito.getId(), idEmpresa,
							com.saa.rubros.TipoAsientos.FACTURAS_VENTA,
							fechaAsiento, obsAsiento, usuarioAsiento);

			com.saa.model.cnt.Asiento asientoAttached =
					em.find(com.saa.model.cnt.Asiento.class, asientoGenerado.getCodigo());
			if (asientoAttached == null) asientoAttached = em.merge(asientoGenerado);
			notaCredito.setAsiento(asientoAttached);
			notaCreditoDaoService.save(notaCredito, notaCredito.getId());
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

	/**
	 * Marca la nota de crédito como autorizada por el SRI en transacción propia
	 * (REQUIRES_NEW): estado 5, número y fecha de autorización, y XML autorizado
	 * en disco. Idempotente.
	 * @param idNotaCredito      : Id de la nota de crédito
	 * @param numeroAutorizacion : Número de autorización devuelto por el SRI
	 * @param fechaAutorizacion  : Fecha de autorización devuelta por el SRI
	 * @param comprobanteXML     : XML autorizado (puede ser null)
	 * @return : true si actualizó el estado, false si ya estaba autorizada
	 */
	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
	public boolean marcarNotaCreditoAutorizada(Long idNotaCredito, String numeroAutorizacion,
			String fechaAutorizacion, String comprobanteXML) throws Throwable {
		System.out.println("Ingresa al metodo marcarNotaCreditoAutorizada con id: " + idNotaCredito);

		NotaCredito nc = em.find(NotaCredito.class, idNotaCredito);
		if (nc == null) {
			throw new IncomeException("Nota de Crédito con ID " + idNotaCredito + " no encontrada.");
		}
		com.saa.ejb.cxc.util.ComprobanteAnulado.exigirNoAnulado(nc.getEstado(), nc.getEstadoEmision(), "la nota de crédito");
		if (Long.valueOf(5L).equals(nc.getEstado())) {
			System.out.println("ℹ Nota de crédito ya estaba en estado 5.");
			return false;
		}

		nc.setEstado(5L);
		nc.setEstadoEmision(1L);
		if (numeroAutorizacion != null && !numeroAutorizacion.isEmpty()) {
			nc.setAutorizacion(numeroAutorizacion);
		}
		if (fechaAutorizacion != null && !fechaAutorizacion.isEmpty()) {
			nc.setFechaAutorizacion(parseFechaAutorizacion(fechaAutorizacion));
		}

		Long idFacturador = nc.getFacturador() != null ? nc.getFacturador().getId() : null;
		if (comprobanteXML != null && !comprobanteXML.isEmpty() && idFacturador != null) {
			try {
				String resourcesPath = getBaseUploadDirectory() + "resources/" + idFacturador;
				java.nio.file.Path pathAutorizado = java.nio.file.Paths.get(
						resourcesPath + "/docs/a/" + nc.getClave() + ".xml");
				java.nio.file.Files.createDirectories(pathAutorizado.getParent());
				java.nio.file.Files.write(pathAutorizado, comprobanteXML.getBytes("UTF-8"));
				PathNotaCredito pathA = new PathNotaCredito();
				pathA.setNotaCredito(nc);
				pathA.setPath("resources/" + idFacturador + "/docs/a/" + nc.getClave() + ".xml");
				pathA.setAlterno(5L);
				pathNotaCreditoDaoService.save(pathA, null);
				System.out.println("✓ XML autorizado guardado.");
			} catch (Exception xmlEx) {
				System.err.println("⚠ Error guardando XML autorizado: " + xmlEx.getMessage());
			}
		}

		notaCreditoDaoService.save(nc, nc.getId());
		em.flush();
		System.out.println("✓ Nota de crédito actualizada a estado AUTORIZADA (5). Aut: " + numeroAutorizacion);
		return true;
	}

	/**
	 * Registra el abono de la nota de crédito sobre la factura afectada, en
	 * transacción propia (REQUIRES_NEW). Idempotente: si el abono ya existe no
	 * lo duplica.
	 * @param idNotaCredito : Id de la nota de crédito (debe tener asiento)
	 * @return : Mapa con aplicado, yaExistia, idAplicacion
	 */
	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
	public java.util.Map<String, Object> aplicarPagoNotaCredito(Long idNotaCredito) throws Throwable {
		System.out.println("Ingresa al metodo aplicarPagoNotaCredito con id: " + idNotaCredito);

		java.util.Map<String, Object> resultado = new java.util.HashMap<>();
		resultado.put("aplicado", false);

		NotaCredito notaCredito = em.find(NotaCredito.class, idNotaCredito);
		if (notaCredito == null) {
			throw new IncomeException("Nota de Crédito con ID " + idNotaCredito + " no encontrada.");
		}
		if (notaCredito.getAsiento() == null) {
			throw new IncomeException("La Nota de Crédito " + idNotaCredito + " no tiene asiento contable: "
					+ "no se puede registrar el abono a la factura.");
		}
		if (notaCredito.getFacturador() == null || notaCredito.getFacturador().getEmpresa() == null) {
			throw new IncomeException("La Nota de Crédito " + idNotaCredito
					+ " no tiene empresa contable configurada en el facturador.");
		}

		List<com.saa.model.cxc.AplicacionPagoCxc> existentes =
				aplicacionPagoCxcDaoService.selectActivasByDocumento("NOTA_CREDITO", idNotaCredito);
		if (existentes != null && !existentes.isEmpty()) {
			resultado.put("yaExistia", true);
			resultado.put("idAplicacion", existentes.get(0).getId());
			System.out.println("ℹ El abono a la factura ya estaba registrado: id=" + existentes.get(0).getId());
			return resultado;
		}

		Long idEmpresa = notaCredito.getFacturador().getEmpresa().getCodigo();
		String usuario = usuarioValidacionService.validar(notaCredito.getUsuario());

		try {
			com.saa.model.cxc.AplicacionPagoCxc aplicacion =
					aplicacionPagoCxcService.aplicarNotaCredito(
							notaCredito, notaCredito.getAsiento(), idEmpresa, usuario);
			resultado.put("aplicado", true);
			resultado.put("idAplicacion", aplicacion.getId());
			System.out.println("✓ Abono a la factura registrado: id=" + aplicacion.getId());
		} catch (Throwable e) {
			sessionContext.setRollbackOnly();
			throw e;
		}
		return resultado;
	}

	/**
	 * ÍTEM 26, encargo 2026-09-10. Contabiliza una nota de crédito YA AUTORIZADA a la que no se
	 * le completó el cierre. No escribe lógica nueva: reusa {@code generarContabilidadNotaCredito}
	 * y, si aplicó, {@code aplicarPagoNotaCredito}. Mismo patrón que
	 * {@code cerrarContabilidadYCruceRetencionV2} (RetencionV2ServiceImpl): un error en
	 * cualquiera de los dos pasos no tumba la respuesta, y si falta una cuenta contable se
	 * detalla en {@code erroresContables}.
	 */
	@Override
	public java.util.Map<String, Object> contabilizarNotaCredito(Long idNotaCredito) throws Throwable {
		System.out.println("=== contabilizarNotaCredito | idNotaCredito=" + idNotaCredito + " ===");

		// selectById lanza NoResultException si no existe -- nunca null.
		NotaCredito notaCredito = notaCreditoDaoService.selectById(idNotaCredito, NombreEntidadesCobro.NOTA_CREDITO);

		Long estado = notaCredito.getEstado();
		if (estado == null || estado.longValue() != 5L) {
			throw new IncomeException("La nota de crédito " + idNotaCredito + " no está autorizada (estado="
					+ estado + "). Sólo se puede contabilizar un documento autorizado.");
		}

		boolean teniaAsientoAntes = (notaCredito.getAsiento() != null);
		List<com.saa.model.cxc.AplicacionPagoCxc> aplicacionesAntes =
				aplicacionPagoCxcDaoService.selectActivasByDocumento("NOTA_CREDITO", idNotaCredito);
		boolean teniaCruceAntes = aplicacionesAntes != null && !aplicacionesAntes.isEmpty();

		java.util.Map<String, Object> resultado = new java.util.HashMap<>();
		boolean asientoOk = false;
		String advertenciaAsiento = null;
		try {
			java.util.Map<String, Object> resAsiento = self().generarContabilidadNotaCredito(idNotaCredito);
			if (Boolean.TRUE.equals(resAsiento.get("aplica"))) {
				asientoOk = true;
				resultado.put("asiento", resAsiento.get("numeroAlterno"));
				resultado.put("idAsiento", resAsiento.get("idAsiento"));
			}
		} catch (Throwable e) {
			advertenciaAsiento = "No se pudo generar el asiento contable: " + e.getMessage();
			System.err.println("⚠ Error en asiento contable de la NC " + idNotaCredito + ": " + e.getMessage());
			e.printStackTrace();
			try {
				if (notaCredito.getFacturador() != null && notaCredito.getFacturador().getEmpresa() != null) {
					Long idEmpresa = notaCredito.getFacturador().getEmpresa().getCodigo();
					@SuppressWarnings("unchecked")
					java.util.List<com.saa.model.cxc.DetalleNotaCredito> detalles = em.createQuery(
							"select d from DetalleNotaCredito d where d.notaCredito.id = :id")
							.setParameter("id", idNotaCredito).getResultList();
					java.util.List<String> erroresContables = asientoContableService.validarCuentasContablesNC(
							notaCredito.getTitular(), detalles, idEmpresa);
					resultado.put("erroresContables", erroresContables);
				}
			} catch (Throwable ve) {
				System.err.println("⚠ No se pudo detallar erroresContables: " + ve.getMessage());
			}
		}

		String advertenciaAplicacion = null;
		if (asientoOk) {
			try {
				java.util.Map<String, Object> resAplicacion = self().aplicarPagoNotaCredito(idNotaCredito);
				resultado.put("aplicacionPago", resAplicacion.get("idAplicacion"));
			} catch (Throwable e) {
				advertenciaAplicacion = "El asiento se generó, pero no se pudo registrar el abono a la "
						+ "factura: " + e.getMessage();
				System.err.println("⚠ Error al registrar el abono de la NC " + idNotaCredito + ": " + e.getMessage());
				e.printStackTrace();
			}
		}

		boolean exito = (advertenciaAsiento == null) && (advertenciaAplicacion == null);
		boolean yaEstabaCompleto = teniaAsientoAntes && teniaCruceAntes;
		resultado.put("exito", exito);
		resultado.put("yaEstabaCompleto", yaEstabaCompleto);
		if (exito) {
			resultado.put("mensaje", yaEstabaCompleto
					? "La nota de crédito ya tenía asiento y abono a la factura."
					: "Asiento y abono a la factura registrados.");
		} else {
			resultado.put("mensaje", advertenciaAsiento != null ? advertenciaAsiento : advertenciaAplicacion);
		}
		return resultado;
	}

	// =========================================================================
	// anularNotaCredito
	// =========================================================================

	@Override
	public java.util.List<java.util.Map<String, Object>> movimientosRelacionadosNotaCredito(Long idNotaCredito)
			throws Throwable {
		System.out.println("=== movimientosRelacionadosNotaCredito | id=" + idNotaCredito + " ===");
		java.util.List<java.util.Map<String, Object>> lista = new java.util.ArrayList<>();
		if (idNotaCredito == null) {
			return lista;
		}
		for (com.saa.model.cxc.AplicacionPagoCxc aplicacion
				: aplicacionPagoCxcDaoService.selectActivasByDocumento("NOTA_CREDITO", idNotaCredito)) {
			java.util.Map<String, Object> fila = new java.util.HashMap<>();
			fila.put("idAplicacion", aplicacion.getId());
			fila.put("idFactura", aplicacion.getFactura() != null ? aplicacion.getFactura().getId() : null);
			fila.put("montoAplicado", aplicacion.getMontoAplicado());
			fila.put("fechaAplicacion", aplicacion.getFechaAplicacion() != null
					? aplicacion.getFechaAplicacion().toString() : null);
			lista.add(fila);
		}
		return lista;
	}

	@Override
	public java.util.Map<String, Object> anularNotaCredito(Long idNotaCredito, String motivo, String usuario,
			Long idUsuario, boolean anularEnCascada) throws Throwable {
		// U-3: lo primero, el usuario que anula existe (antes, vacío se grababa como «SISTEMA»).
		usuario = usuarioValidacionService.validar(usuario);
		System.out.println("=== anularNotaCredito | id=" + idNotaCredito + " | usuario=" + usuario
				+ " | anularEnCascada=" + anularEnCascada + " ===");
		java.util.Map<String, Object> resultado = new java.util.HashMap<>();
		resultado.put("exito", false);

		com.saa.model.cxc.NotaCredito nc = notaCreditoDaoService.selectById(idNotaCredito, NombreEntidadesCobro.NOTA_CREDITO);
		if (nc == null) {
			resultado.put("mensaje", "Nota de Crédito con ID " + idNotaCredito + " no encontrada.");
			return resultado;
		}
		if (Long.valueOf(com.saa.rubros.Estado.INACTIVO).equals(nc.getEstado())) {
			resultado.put("mensaje", "La Nota de Crédito ya se encuentra anulada.");
			return resultado;
		}

		String usuarioAnulacion = usuario; // validado al entrar al método
		String motivoFinal      = (motivo  != null && !motivo.trim().isEmpty())  ? motivo.trim()  : "Anulación manual";
		java.time.LocalDateTime ahora = java.time.LocalDateTime.now();

		// Movimientos relacionados (ítem 14): esta nota puede estar pagando una o más facturas.
		java.util.List<com.saa.model.cxc.AplicacionPagoCxc> movimientos =
				aplicacionPagoCxcDaoService.selectActivasByDocumento("NOTA_CREDITO", idNotaCredito);
		if (!movimientos.isEmpty()) {
			if (!anularEnCascada) {
				StringBuilder detalle = new StringBuilder();
				for (com.saa.model.cxc.AplicacionPagoCxc m : movimientos) {
					if (detalle.length() > 0) detalle.append("; ");
					detalle.append("factura ").append(m.getFactura() != null ? m.getFactura().getId() : "?")
							.append(" por $").append(m.getMontoAplicado()).append(" (id aplicación ").append(m.getId()).append(")");
				}
				throw new IncomeException("No se puede anular la nota de crédito " + idNotaCredito
						+ ": está pagando " + movimientos.size() + " factura(s) sin reversar: " + detalle
						+ ". Reenvíe la anulación con anularEnCascada=true para reversar esos cruces junto con la nota.");
			}
			int reversadas = aplicacionPagoCxcService.revertirAplicacionesDeDocumento(
					"NOTA_CREDITO", idNotaCredito,
					"Anulación en cascada de la nota de crédito " + idNotaCredito + ": " + motivoFinal, idUsuario);
			if (reversadas > 0) {
				resultado.put("aplicacionesReversadas", reversadas);
				System.out.println("✓ Aplicaciones de cobro reversadas: " + reversadas);
			}
		}

		// Anular asiento contable vinculado (si existe)
		if (nc.getAsiento() != null && nc.getAsiento().getCodigo() != null) {
			// U-5b: sin try/catch: si el asiento falla, falla el proceso entero (nada queda sin asiento).
			com.saa.model.cnt.Asiento asiento = em.find(com.saa.model.cnt.Asiento.class, nc.getAsiento().getCodigo());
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

		nc.setEstado(Long.valueOf(com.saa.rubros.Estado.INACTIVO));
		nc.setEstadoEmision(3L); // 3 = ANULADA (tsri lsri 603)
		nc.setMotivoAnulacion(motivoFinal);
		nc.setFechaAnulacion(ahora);
		nc.setUsuarioAnulacion(usuarioAnulacion);
		notaCreditoDaoService.save(nc, nc.getId());
		em.flush();

		System.out.println("✓ Nota de Crédito anulada: " + idNotaCredito);
		resultado.put("exito", true);
		resultado.put("mensaje", "Nota de Crédito N° " + nvl(nc.getNumero(), String.valueOf(idNotaCredito)) + " anulada correctamente.");
		resultado.put("idNotaCredito", idNotaCredito);
		resultado.put("motivoAnulacion", motivoFinal);
		resultado.put("fechaAnulacion", ahora.toString());
		resultado.put("usuarioAnulacion", usuarioAnulacion);
		return resultado;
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
	
	/**
	 * Obtiene y actualiza el secuencial para un punto de emisión y tipo de documento
	 */
	/** Lote 12 (VCN #6): el secuencial lo da el servicio compartido, que bloquea la fila (antes: leer, sumar 1 y escribir sin bloqueo). */
	@jakarta.ejb.EJB
	private com.saa.ejb.cxc.service.SecuencialComprobanteService secuencialComprobanteService;

	private String obtenerSecuencial(Long idPtoEmision, String tipoDoc) throws Exception {
		return secuencialComprobanteService.siguienteSecuencial(idPtoEmision, tipoDoc);
	}
	
	/**
	 * Genera la clave de acceso usando el algoritmo módulo 11
	 */
	private String generarClaveAcceso(NotaCredito notaCredito, String tipoComprobante, Long ambiente, 
			String tipoEmision, String secuencial) {
		
		DateTimeFormatter formatter = DateTimeFormatter.ofPattern("ddMMyyyy");
		String fechaClave = notaCredito.getFecha().format(formatter);
		
		String ruc = notaCredito.getFacturador().getNumDoc();
		String codClave = notaCredito.getFacturador().getCodClave();
		
		String claveSinDV = fechaClave + tipoComprobante + ruc + ambiente + 
				notaCredito.getNumEstablecimiento() + notaCredito.getNumPtoEmision() + 
				secuencial + codClave + tipoEmision;
		
		int digitoVerificador = calcularModulo11(claveSinDV);
		String claveCompleta = claveSinDV + digitoVerificador;
		
		return claveCompleta;
	}
	
	/**
	 * Calcula el dígito verificador usando módulo 11
	 */
	private int calcularModulo11(String cadena) {
		String invertida = new StringBuilder(cadena).reverse().toString();
		
		int suma = 0;
		int factor = 2;
		
		for (int i = 0; i < invertida.length(); i++) {
			int digito = Character.getNumericValue(invertida.charAt(i));
			suma += digito * factor;
			
			if (factor == 7) {
				factor = 2;
			} else {
				factor++;
			}
		}
		
		int dv = 11 - (suma % 11);
		
		if (dv == 10) {
			return 1;
		} else if (dv == 11) {
			return 0;
		} else {
			return dv;
		}
	}
	
	/**
	 * Obtiene el directorio base de uploads desde la variable de sistema
	 * (misma lógica que FileService)
	 */

	/**
	 * Genera el PDF RIDE de la nota de crédito consultando directamente la BD.
	 * Estructura idéntica al PDF de factura, adaptada para tablas NTCR/DTNC.
	 */
	private byte[] generarPDFNotaCredito(NotaCredito ncObj, Long idFacturador, String clave,
			String pathLogoParam, Long ambiente) {
		try {
			System.out.println("Generando PDF RIDE NC para clave: " + clave);

			// ── BLOQUE 1: Datos principales ──────────────────────────────────
			jakarta.persistence.Query q1 = em.createNativeQuery(
				"SELECT nc.ID, nc.AMBIENTE, nc.AUTORIZACION, nc.FECHAAUTORIZACION, nc.NUMERO, nc.CLAVE, " +
				"       nc.FECHA, nc.SUBTOTAL, nc.TOTAL, nc.SUBCERO, nc.VIVA, nc.DESCUENTO, " +
				"       nc.OBSERVACION, nc.TIPODOCMODIFICADO, nc.NUMDOCMODIFICADO, nc.FECHAEMISIONDM, " +
				"       nc.PTOEMISION, " +
				"       fc.ID, fc.NUMDOC, fc.RAZONSOCIAL, fc.NOMBRECOMERCIAL, " +
				"       fc.MAIL, fc.TELEFONO, fc.LOGO, fc.DIRECCION, " +
				"       fc.MICROEMPRESA, fc.RIMPE, fc.POPULARRIMPE, " +
				"       fc.CONTRIBUYENTEESPECIAL, fc.CONTABILIDAD, fc.AGENTERETENCION, " +
				"       COALESCE(NULLIF(t.TTLRRZSC, ''), t.TTLRNMBR), t.TTLRIDNT, t.TTLRDRCC, t.TTLRMLLL, t.TTLRTLFN " +
				"FROM CBR.NTCR nc " +
				"JOIN CBR.FCDR fc ON nc.FACTURADOR = fc.ID " +
				"JOIN TSR.TTLR t  ON nc.TITULAR = t.TTLRCDGO " +
				"WHERE nc.CLAVE = :clave");
			q1.setParameter("clave", clave);
			Object[] row = (Object[]) q1.getSingleResult();

			Long   idNC              = toLong(row[0]);
			int    idAmb             = toInt(row[1]);
			String autorizacion      = str(row[2]);
			String fechaAutorizacion = str(row[3]);
			String numNC             = str(row[4]);
			String claveAcceso       = str(row[5]);
			String fecha             = str(row[6]);
			double subtotal12        = toDouble(row[7]);
			double total             = toDouble(row[8]);
			double subcero           = toDouble(row[9]);
			double vIVA              = toDouble(row[10]);
			double descuento         = toDouble(row[11]);
			String observacion       = str(row[12]);
			String tipoDocMod        = str(row[13]);
			String numDocMod         = str(row[14]);
			String fechaEmisionDM    = str(row[15]);
			Long   idPtoEmision      = toLong(row[16]);
			String ruc               = str(row[18]);
			String razonSocial       = str(row[19]);
			String nombreComercial   = str(row[20]);
			String mailFcdr          = str(row[21]);
			String telFcdr           = str(row[22]);
			String logo              = str(row[23]);
			String dirFcdr           = str(row[24]);
			int    microEmpresa      = toInt(row[25]);
			int    rimpe             = toInt(row[26]);
			int    rimpePopular      = toInt(row[27]);
			String contribuyenteEspecial = str(row[28]);
			int    contabilidad      = toInt(row[29]);
			String agenteRetencion   = str(row[30]);
			String nomCmdr           = str(row[31]);
			String numDocCmdr        = str(row[32]);
			String dirCmdr           = str(row[33]);
			String mailCmdr          = str(row[34]);
			String telCmdr           = str(row[35]);

			// ── BLOQUE 2: Establecimiento ────────────────────────────────────
			String estNombre = "", estDireccion = "", estTelefono = "";
			boolean esMatriz = true;
			String obsEstablecimiento = "";
			try {
				jakarta.persistence.Query q2 = em.createNativeQuery(
					"SELECT b.NOMBRE, b.DIRECCION, b.TELEFONO, b.MATRIZ, a.OBSERVACION " +
					"FROM CBR.PTEM a JOIN CBR.ESTB b ON a.ESTABLECIMIENTO = b.ID " +
					"WHERE a.ID = :id");
				q2.setParameter("id", idPtoEmision);
				Object[] est = (Object[]) q2.getSingleResult();
				estNombre          = str(est[0]);
				estDireccion       = str(est[1]);
				estTelefono        = str(est[2]);
				esMatriz           = toInt(est[3]) == 1;
				obsEstablecimiento = str(est[4]);
			} catch (Exception ignored) {}

			// ── BLOQUE 3: IVA general (VCN #11): el del propio documento; sin el, la tarifa general activa del catalogo ──
			Long porcDocumento = null;
			try {
				porcDocumento = em.createQuery("select max(d.porcentajeIVA) from DetalleNotaCredito d where d.notaCredito.id = :id", Long.class)
					.setParameter("id", ncObj.getId()).getSingleResult();
			} catch (Exception ignored) {}
			int valorIvaGeneral = tarifaIvaService.porcentajeGeneral(porcDocumento);

			// ── BLOQUE 4: Logo ───────────────────────────────────────────────
			String logoPath = "";
			if (logo != null && !logo.isEmpty()) {
				String baseDir = getBaseUploadDirectory();
				String candidato = logo.startsWith("/") || logo.contains(":\\") ? logo : baseDir + logo;
				if (java.nio.file.Files.exists(java.nio.file.Paths.get(candidato))) logoPath = candidato;
			}
			if (logoPath.isEmpty() && pathLogoParam != null && !pathLogoParam.isEmpty()) {
				String baseDir = getBaseUploadDirectory();
				String candidato = baseDir + pathLogoParam;
				if (java.nio.file.Files.exists(java.nio.file.Paths.get(candidato))) logoPath = candidato;
			}

			// ── BLOQUE 5: Campos calculados ──────────────────────────────────
			String ambStr = (idAmb == 2) ? "PRODUCCIÓN" : "PRUEBAS";
			String tipoEmpresa = "";
			if (microEmpresa == 1)       tipoEmpresa = "CONTRIBUYENTE RÉGIMEN MICROEMPRESAS";
			else if (rimpe == 1)         tipoEmpresa = "CONTRIBUYENTE RÉGIMEN RIMPE";
			else if (rimpePopular == 1)  tipoEmpresa = "CONTRIBUYENTE NEGOCIO POPULAR - RÉGIMEN RIMPE";

			String dirFcdrCompleta = dirFcdr;
			String telFcdrCompleta = telFcdr;
			if (!esMatriz && !estNombre.isEmpty()) {
				dirFcdrCompleta = dirFcdr + " | Suc: " + estNombre + " - " + estDireccion;
				telFcdrCompleta = telFcdr + " / " + estTelefono;
			}
			String contabilidadStr = (contabilidad == 1) ? "SI" : "NO";
			String iaObservacion = (obsEstablecimiento + " " + observacion).trim();
			double subtotalSinImp = subtotal12 + subcero;

			// ── BLOQUE 6: Parámetros para Jasper ────────────────────────────
			java.util.Map<String, Object> p = new java.util.HashMap<>();
			p.put("P_ID_NOTA_CREDITO",         idNC);
			p.put("P_CLAVE",                   claveAcceso);
			p.put("P_PATH_LOGO",               logoPath);
			// Facturador
			p.put("P_RUC_FACTURADOR",          ruc);
			p.put("P_RAZON_SOCIAL",            razonSocial);
			p.put("P_NOMBRE_COMERCIAL",        nombreComercial != null ? nombreComercial : "");
			p.put("P_DIRECCION_FCDR",          dirFcdrCompleta);
			p.put("P_TELEFONO_FCDR",           telFcdrCompleta);
			p.put("P_EMAIL_FCDR",              mailFcdr);
			p.put("P_TIPO_EMPRESA",            tipoEmpresa);
			p.put("P_AGENTE_RETENCION",        agenteRetencion != null ? agenteRetencion : "");
			p.put("P_CONTRIBUYENTE_ESPECIAL",  contribuyenteEspecial != null ? contribuyenteEspecial : "");
			p.put("P_OBLIGADO_CONTABILIDAD",   contabilidadStr);
			// Nota de Crédito
			p.put("P_NUMERO_NC",               numNC);
			p.put("P_NUMERO_AUTORIZACION",     autorizacion != null ? autorizacion : claveAcceso);
			p.put("P_FECHA_EMISION",           fecha);
			p.put("P_FECHA_AUTORIZACION",      fechaAutorizacion != null ? fechaAutorizacion : "");
			p.put("P_AMBIENTE",                ambStr);
			p.put("P_TIPO_DOC_MODIFICADO",     tipoDocMod);
			p.put("P_NUM_DOC_MODIFICADO",      numDocMod);
			p.put("P_FECHA_EMISION_DOC_MOD",   fechaEmisionDM);
			// Comprador
			p.put("P_RAZON_SOCIAL_COMPRADOR",   nomCmdr);
			p.put("P_IDENTIFICACION_COMPRADOR", numDocCmdr);
			p.put("P_DIRECCION_COMPRADOR",      dirCmdr);
			p.put("P_EMAIL_COMPRADOR",          mailCmdr);
			// Totales
			p.put("P_PORC_IVA",               valorIvaGeneral);
			p.put("P_SUBTOTAL_IVA",           subtotal12);
			p.put("P_SUBTOTAL_0",             subcero);
			p.put("P_SUBTOTAL_SIN_IMP",       subtotalSinImp);
			p.put("P_DESCUENTO",              descuento);
			p.put("P_IVA",                    vIVA);
			p.put("P_TOTAL",                  total);
			p.put("P_INFO_ADICIONAL",         "Teléfonos: " + telCmdr + "\nObservación: " + iaObservacion);

			// ── BLOQUE 7: Generar PDF ────────────────────────────────────────
			byte[] pdfBytes = reporteService.generarReporte("cxc", "RPRT_RIDE_NOTA_CREDITO", p, "PDF");
			System.out.println("✓ PDF RIDE NC generado correctamente ("
					+ (pdfBytes != null ? pdfBytes.length : 0) + " bytes)");
			return pdfBytes;

		} catch (Exception e) {
			System.err.println("Error generando PDF RIDE NC: " + e.getMessage());
			e.printStackTrace();
			return null;
		}
	}

	// ── Helpers de conversión para native query ──────────────────────────────
	private String str(Object o)      { return o != null ? o.toString() : ""; }

	@Override
	public java.util.Map<String, Object> reenviarEmail(Long idNotaCredito, String destinatarios) throws Throwable {
		System.out.println("=== reenviarEmail NC | id=" + idNotaCredito + " | destinatarios=" + destinatarios + " ===");
		java.util.Map<String, Object> resultado = new java.util.HashMap<>();
		resultado.put("exito", false);

		if (destinatarios == null || destinatarios.trim().isEmpty()) {
			resultado.put("mensaje", "Debe especificar al menos un correo electrónico destinatario.");
			return resultado;
		}

		com.saa.model.cxc.NotaCredito nc =
				notaCreditoDaoService.selectById(idNotaCredito, com.saa.model.cxc.NombreEntidadesCobro.NOTA_CREDITO);
		if (nc == null) {
			resultado.put("mensaje", "No se encontró la nota de crédito con ID: " + idNotaCredito);
			return resultado;
		}
		if (!Long.valueOf(5L).equals(nc.getEstado())) {
			resultado.put("mensaje", "Solo se puede reenviar el email de notas de crédito autorizadas. Estado actual: " + nc.getEstado());
			return resultado;
		}

		String clave        = nc.getClave();
		Long idFacturador   = nc.getFacturador().getId();
		String resourcesPath = getBaseUploadDirectory() + "resources/" + idFacturador;

		// Leer XML autorizado
		String xmlAutorizado = null;
		try {
			java.nio.file.Path pXml = java.nio.file.Paths.get(resourcesPath + "/docs/nc/a/" + clave + ".xml");
			if (java.nio.file.Files.exists(pXml))
				xmlAutorizado = new String(java.nio.file.Files.readAllBytes(pXml), "UTF-8");
		} catch (Exception e) { System.err.println("⚠ Error leyendo XML NC: " + e.getMessage()); }

		// Leer PDF, o regenerarlo si no existe (cubre documentos anteriores al fix)
		byte[] pdfBytes = null;
		try {
			java.nio.file.Path pPdf = java.nio.file.Paths.get(resourcesPath + "/docs/nc/a/" + clave + ".pdf");
			if (java.nio.file.Files.exists(pPdf)) {
				pdfBytes = java.nio.file.Files.readAllBytes(pPdf);
				System.out.println("✓ PDF NC leído desde disco.");
			} else {
				System.out.println("ℹ PDF NC no encontrado en disco. Regenerando...");
				try {
					pdfBytes = generarPDFNotaCredito(nc, idFacturador, clave, null, nc.getAmbiente());
					if (pdfBytes != null && pdfBytes.length > 0) {
						java.nio.file.Files.createDirectories(pPdf.getParent());
						java.nio.file.Files.write(pPdf, pdfBytes);
						System.out.println("✓ PDF NC regenerado y guardado en disco.");
					}
				} catch (Exception pdfEx) {
					System.err.println("⚠ No se pudo regenerar el PDF NC: " + pdfEx.getMessage());
				}
			}
		} catch (Exception e) { System.err.println("⚠ Error leyendo/regenerando PDF NC: " + e.getMessage()); }

		String razonSocial = nc.getFacturador() != null
				? nvl(nc.getFacturador().getRazonSocial(), nvl(nc.getFacturador().getNombre(), "")) : "";
		String numeroDoc = nvl(nc.getNumero(), clave);

		String[] lista = destinatarios.split(";");
		java.util.List<String> enviados = new java.util.ArrayList<>();
		java.util.List<String> fallidos = new java.util.ArrayList<>();
		for (String mail : lista) {
			String m = mail.trim();
			if (m.isEmpty()) continue;
			try {
				emailFacturaService.enviarFacturaAutorizada(m, numeroDoc, clave, razonSocial, "Nota de Crédito", xmlAutorizado, pdfBytes);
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
	private double toDouble(Object o) { return o != null ? ((Number) o).doubleValue() : 0.0; }
	private int    toInt(Object o)    { return o != null ? ((Number) o).intValue()    : 0; }
	private Long   toLong(Object o)   { return o != null ? ((Number) o).longValue()   : 0L; }
	private Double nvlD(Double v)     { return v != null ? v : 0.0; }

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
			log.println("Respuesta WS1: " + respuestaCompleta);

			javax.xml.parsers.DocumentBuilderFactory dbf = javax.xml.parsers.DocumentBuilderFactory.newInstance();
			dbf.setNamespaceAware(true);
			org.w3c.dom.Element docEl = dbf.newDocumentBuilder()
					.parse(new java.io.ByteArrayInputStream(respuestaCompleta.getBytes("UTF-8")))
					.getDocumentElement();

			NodeList estadoList = docEl.getElementsByTagNameNS("*", "estado");
			if (estadoList.getLength() == 0) estadoList = docEl.getElementsByTagName("estado");
			if (estadoList.getLength() > 0) {
				String estado = estadoList.item(0).getTextContent();
				NodeList mensajeList = docEl.getElementsByTagNameNS("*", "mensaje");
				if (mensajeList.getLength() == 0) mensajeList = docEl.getElementsByTagName("mensaje");
				if (mensajeList.getLength() > 0) {
					String mensaje = mensajeList.item(0).getTextContent();
					if (mensaje != null && mensaje.contains("CLAVE ACCESO REGISTRADA")) {
						return "CLAVE ACCESO REGISTRADA";
					}
				}
				return estado;
			}
			return "SIN_RESPUESTA";
		} catch (Exception e) {
			log.println("Error en llamarRecepcionSRI: " + e.getMessage());
			e.printStackTrace(log);
			throw e;
		}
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

			String responseStr = com.saa.ejb.cxc.util.SriHttpUtil.enviarSoap(url, soapEnvelope);
			System.out.println(">>> XML RESPUESTA WS2 (Autorización SRI - NC):\n" + responseStr);

			ResultadoAutorizacion resultado = new ResultadoAutorizacion();
			resultado.respuestaCompleta = responseStr;

			javax.xml.parsers.DocumentBuilderFactory dbf = javax.xml.parsers.DocumentBuilderFactory.newInstance();
			dbf.setNamespaceAware(true);
			org.w3c.dom.Element docEl = dbf.newDocumentBuilder()
					.parse(new java.io.ByteArrayInputStream(responseStr.getBytes("UTF-8")))
					.getDocumentElement();

			NodeList estadoList = docEl.getElementsByTagNameNS("*", "estado");
			if (estadoList.getLength() > 0) resultado.estado = estadoList.item(0).getTextContent();

			NodeList numAuthList = docEl.getElementsByTagNameNS("*", "numeroAutorizacion");
			if (numAuthList.getLength() > 0) resultado.numeroAutorizacion = numAuthList.item(0).getTextContent();

			NodeList fechaAuthList = docEl.getElementsByTagNameNS("*", "fechaAutorizacion");
			if (fechaAuthList.getLength() > 0) resultado.fechaAutorizacion = fechaAuthList.item(0).getTextContent();

			NodeList comprobanteList = docEl.getElementsByTagNameNS("*", "comprobante");
			if (comprobanteList.getLength() > 0) resultado.comprobanteXML = comprobanteList.item(0).getTextContent();

			NodeList mensajesList = docEl.getElementsByTagNameNS("*", "mensaje");
			if (mensajesList.getLength() > 0) {
				org.w3c.dom.Node msgNode = mensajesList.item(0);
				NodeList idList   = ((org.w3c.dom.Element) msgNode).getElementsByTagNameNS("*", "identificador");
				NodeList msgList  = ((org.w3c.dom.Element) msgNode).getElementsByTagNameNS("*", "mensaje");
				NodeList infoList = ((org.w3c.dom.Element) msgNode).getElementsByTagNameNS("*", "informacionAdicional");
				if (idList.getLength()   > 0) resultado.mensajeId            = idList.item(0).getTextContent();
				if (msgList.getLength()  > 0) resultado.mensaje              = msgList.item(0).getTextContent();
				if (infoList.getLength() > 0) resultado.informacionAdicional = infoList.item(0).getTextContent();
			}

			return resultado;
		} catch (Exception e) {
			System.err.println(">>> ERROR en llamarAutorizacionSRI NC: " + e.getMessage());
			e.printStackTrace();
			throw e;
		}
	}

	private String getBaseUploadDirectory() {
		String uploadDir = System.getProperty("saa.upload.dir");
		if (uploadDir != null && !uploadDir.trim().isEmpty()) {
			return uploadDir.endsWith("/") || uploadDir.endsWith("\\") ? uploadDir : uploadDir + "/";
		}

		// Verificar variable de entorno
		uploadDir = System.getenv("SAA_UPLOAD_DIR");
		if (uploadDir != null && !uploadDir.trim().isEmpty()) {
			return uploadDir.endsWith("/") || uploadDir.endsWith("\\") ? uploadDir : uploadDir + "/";
		}

		// Directorio por defecto basado en el sistema operativo
		String userHome = System.getProperty("user.home");
		String osName = System.getProperty("os.name").toLowerCase();

		if (osName.contains("windows")) {
			return userHome + "/saa-uploads/";
		} else {
			return "/opt/saa-uploads/";
		}
	}

	// =========================================================================
	// consultarYActualizarEstadoNotaCredito
	// =========================================================================
	/**
	 * Punto de recuperación: consulta el estado en el SRI y completa lo que haya
	 * quedado pendiente (estado, asiento contable, abono a la factura). Sin
	 * transacción propia — cada etapa se confirma por separado.
	 */
	@Override
	@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
	public java.util.Map<String, Object> consultarYActualizarEstadoNotaCredito(Long idNotaCredito) throws Throwable {
		System.out.println("=== consultarYActualizarEstadoNotaCredito | id=" + idNotaCredito + " ===");
		java.util.Map<String, Object> resultado = new java.util.HashMap<>();
		resultado.put("exito", false);

		// 1. Cargar la nota de crédito
		NotaCredito nc = notaCreditoDaoService.selectById(idNotaCredito, NombreEntidadesCobro.NOTA_CREDITO);
		if (nc == null) {
			resultado.put("mensaje", "Nota de crédito con ID " + idNotaCredito + " no encontrada.");
			return resultado;
		}
		if (com.saa.ejb.cxc.util.ComprobanteAnulado.es(nc.getEstado(), nc.getEstadoEmision())) {
			resultado.put("estado", "ANULADA");
			resultado.put("estadoActual", nc.getEstado());
			resultado.put("mensaje", com.saa.ejb.cxc.util.ComprobanteAnulado.mensaje("la nota de crédito"));
			return resultado;
		}
		if (nc.getClave() == null || nc.getClave().isEmpty()) {
			resultado.put("mensaje", "La nota de crédito no tiene clave de acceso registrada.");
			return resultado;
		}

		Long ambiente = nc.getAmbiente() != null ? nc.getAmbiente() : 1L;
		String clave = nc.getClave();
		Long idFacturador = nc.getFacturador() != null ? nc.getFacturador().getId() : null;
		resultado.put("clave", clave);
		resultado.put("estadoActual", nc.getEstado());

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
			resultado.put("mensaje", "El SRI indica que la nota de crédito NO está autorizada. Estado: " + ra.estado
					+ " | " + nvl(ra.mensaje, "") + " " + nvl(ra.informacionAdicional, ""));
			return resultado;
		}

		// 3. SRI devuelve AUTORIZADO → actualizar (transacción propia)
		boolean actualizada;
		try {
			actualizada = self().marcarNotaCreditoAutorizada(
					idNotaCredito, ra.numeroAutorizacion, ra.fechaAutorizacion, ra.comprobanteXML);
		} catch (Throwable e) {
			resultado.put("mensaje", "El SRI autorizó la NC pero no se pudo actualizar su estado: "
					+ e.getMessage());
			resultado.put("error", e.getMessage());
			System.err.println("⚠ Error actualizando estado de la NC: " + e.getMessage());
			return resultado;
		}
		resultado.put("notaCreditoActualizada", actualizada);

		// 4. Generar asiento contable si no tiene (transacción propia)
		boolean asientoGenerado = false;
		boolean asientoDisponible = false;
		System.out.println("PASO 4: Generando asiento contable...");
		try {
			java.util.Map<String, Object> resAsiento = self().generarContabilidadNotaCredito(idNotaCredito);
			asientoGenerado   = Boolean.TRUE.equals(resAsiento.get("generado"));
			asientoDisponible = Boolean.TRUE.equals(resAsiento.get("aplica"));
			if (Boolean.TRUE.equals(resAsiento.get("yaExistia"))) {
				resultado.put("asientoExistente", resAsiento.get("numeroAlterno"));
				System.out.println("ℹ La nota de crédito ya tiene asiento contable.");
			} else if (asientoGenerado) {
				resultado.put("asiento", resAsiento.get("numeroAlterno"));
				resultado.put("idAsiento", resAsiento.get("idAsiento"));
			}
		} catch (Throwable e) {
			resultado.put("contabilidadPendiente", true);
			resultado.put("advertenciaAsiento",
					"Nota de crédito autorizada pero error al generar el asiento contable: " + e.getMessage());
			System.err.println("⚠ Error en asiento contable: " + e.getMessage());
		}
		resultado.put("asientoGenerado", asientoGenerado);

		// 4.1. Registrar el abono a la factura si aún está pendiente
		if (asientoDisponible) {
			try {
				java.util.Map<String, Object> resAplicacion = self().aplicarPagoNotaCredito(idNotaCredito);
				resultado.put("aplicacionPago", resAplicacion.get("idAplicacion"));
			} catch (Throwable e) {
				resultado.put("cruceFacturaPendiente", true);
				resultado.put("advertenciaAplicacion",
						"No se pudo registrar el abono a la factura: " + e.getMessage()
						+ ". Sigue PENDIENTE.");
				System.err.println("⚠ Error al registrar el abono a la factura: " + e.getMessage());
			}
		}

		// 5. Enviar email con XML y PDF
		System.out.println("PASO 5: Enviando email...");
		String destinatario = null;
		if (nc.getTitular() != null) destinatario = nc.getTitular().getEmail();
		try {
			if (destinatario != null && !destinatario.trim().isEmpty() && idFacturador != null) {
				String resourcesPath = getBaseUploadDirectory() + "resources/" + idFacturador;
				String xmlAutorizado = null;
				byte[] pdfBytes = null;
				try {
					java.nio.file.Path pXml = java.nio.file.Paths.get(resourcesPath + "/docs/a/" + clave + ".xml");
					if (java.nio.file.Files.exists(pXml))
						xmlAutorizado = new String(java.nio.file.Files.readAllBytes(pXml), "UTF-8");
					java.nio.file.Path pPdf = java.nio.file.Paths.get(resourcesPath + "/docs/a/" + clave + ".pdf");
					if (java.nio.file.Files.exists(pPdf)) {
						pdfBytes = java.nio.file.Files.readAllBytes(pPdf);
					} else {
						System.out.println("ℹ PDF no encontrado, regenerando...");
						try {
							pdfBytes = generarPDFNotaCredito(nc, idFacturador, clave, null, ambiente);
							if (pdfBytes != null && pdfBytes.length > 0) {
								java.nio.file.Files.createDirectories(java.nio.file.Paths.get(resourcesPath + "/docs/a/"));
								java.nio.file.Files.write(java.nio.file.Paths.get(resourcesPath + "/docs/a/" + clave + ".pdf"), pdfBytes);
								System.out.println("✓ PDF regenerado.");
							}
						} catch (Exception pdfEx) {
							System.err.println("⚠ No se pudo regenerar el PDF: " + pdfEx.getMessage());
						}
					}
				} catch (Exception ioEx) {
					System.err.println("⚠ Error leyendo archivos para email: " + ioEx.getMessage());
				}
				String razonSocial = nc.getFacturador() != null
						? nvl(nc.getFacturador().getRazonSocial(), nvl(nc.getFacturador().getNombre(), "")) : "";
				emailFacturaService.enviarFacturaAutorizada(
						destinatario, nvl(nc.getNumero(), clave),
						clave, razonSocial, "Nota de Crédito", xmlAutorizado, pdfBytes);
				resultado.put("emailEnviado", true);
				resultado.put("emailDestinatario", destinatario);
				System.out.println("✓ Email enviado a: " + destinatario);
			} else {
				resultado.put("emailEnviado", false);
				System.out.println("ℹ Email omitido: no hay dirección de correo.");
			}
		} catch (Exception mailEx) {
			resultado.put("advertenciaEmail",
					"Nota de crédito autorizada pero no se pudo enviar el email: " + mailEx.getMessage());
			resultado.put("emailEnviado", false);
			System.err.println("⚠ Error enviando email: " + mailEx.getMessage());
		}

		resultado.put("exito", true);
		resultado.put("mensaje", "Nota de crédito verificada en el SRI: AUTORIZADA."
				+ (actualizada ? " Estado actualizado." : "")
				+ (asientoGenerado ? " Asiento generado." : "")
				+ (Boolean.TRUE.equals(resultado.get("emailEnviado")) ? " Email enviado a " + destinatario + "." : ""));
		System.out.println("=== consultarYActualizarEstadoNotaCredito COMPLETADO ===");
		return resultado;
	}
}
