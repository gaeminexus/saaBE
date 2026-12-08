package com.saa.ejb.cnt.serviceImpl;

import java.time.LocalDate;

import com.saa.ejb.cnt.estructura.ResultadoEstructura;
import com.saa.ejb.cnt.estructura.SolicitudEstructura;
import com.saa.ejb.cnt.service.TempReportesService;
import com.saa.ejb.cnt.service.IntegridadB17Service;
import com.saa.ejb.cnt.service.ParametroContableService;
import com.saa.ejb.cnt.service.ReglaIntegridadB17;
import com.saa.ejb.cnt.service.dto.ControlCierre;
import com.saa.rubros.CntParametroEstadoFinanciero;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

/** L-7: ver {@link IntegridadB17Service}. Solo lee. */
@Stateless
public class IntegridadB17ServiceImpl implements IntegridadB17Service {

    /** Fallas que el detalle lista; el total siempre se dice. */
    static final int MAXIMO_LISTADAS = 12;

    @EJB private TempReportesService tempReportesService;
    @EJB private ParametroContableService parametroContableService;

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ControlCierre controlIntegridad(Long idEmpresa, LocalDate corte) {
        ControlCierre c = new ControlCierre("B17_G", "B17_OFICIAL", "B17 oficial: líneas, suma de control, padres = hijas, ecuación y renglones en cero");
        try {
            // Mismo servicio que POST /esrp/archivo. preliminar = true porque el mes aun no esta cerrado al evaluar el candado; el CONTENIDO es el mismo (solo cambia el nombre).
            SolicitudEstructura s = new SolicitudEstructura();
            s.setEmpresa(idEmpresa);
            s.setCodigoEstructura("B17");
            s.setFechaCorte(corte);
            s.setPreliminar(Boolean.TRUE);
            ResultadoEstructura r = tempReportesService.calculaRenglones(s.aParametrosBalance());
            if (r.getContenidoArchivo() == null) {
                c.setEstado(ControlCierre.ERROR);
                c.setDetalle("No se pudo generar el B17: la estructura no produjo contenido de archivo (sin formato de archivo, RPRTFRAR).");
                return c;
            }
            ReglaIntegridadB17.Resultado v = ReglaIntegridadB17.validar(r.getContenidoArchivo(), corte.getMonthValue(),
                    grupo(CntParametroEstadoFinanciero.GRUPO_ACTIVO), grupo(CntParametroEstadoFinanciero.GRUPO_PASIVO),
                    grupo(CntParametroEstadoFinanciero.GRUPO_PATRIMONIO), grupo(CntParametroEstadoFinanciero.GRUPO_INGRESOS),
                    grupo(CntParametroEstadoFinanciero.GRUPO_GASTOS));
            c.setValor(Double.valueOf(v.getFallas().size()));
            c.setEsperado(Double.valueOf(0));
            c.setDiferencia(Double.valueOf(v.getFallas().size()));
            StringBuilder sb = new StringBuilder();
            if (!v.getFallas().isEmpty()) {
                c.setEstado(ControlCierre.ERROR);
                sb.append(v.getFallas().size()).append(" falla(s) de integridad del B17 al ").append(corte).append(" (").append(v.getLineasDetalle()).append(" líneas de detalle): ");
                int n = 0;
                for (String f : v.getFallas()) {
                    if (n++ >= MAXIMO_LISTADAS) {
                        sb.append(" ... y ").append(v.getFallas().size() - MAXIMO_LISTADAS).append(" más.");
                        break;
                    }
                    sb.append(n > 1 ? " | " : "").append(f);
                }
            } else if (!v.getAvisos().isEmpty()) {
                c.setEstado(ControlCierre.ADVERTENCIA);
                sb.append("Integridad del B17 al ").append(corte).append(" sin fallas (").append(v.getLineasDetalle()).append(" líneas). ");
            } else {
                c.setEstado(ControlCierre.OK);
                sb.append("B17 al ").append(corte).append(": líneas, suma de control, padres = hijas, ecuación y renglones en cero correctos (").append(v.getLineasDetalle()).append(" líneas).");
            }
            for (String a : v.getAvisos()) {
                sb.append(a);
            }
            c.setDetalle(sb.toString());
        } catch (Throwable e) {
            c.setEstado(ControlCierre.ERROR);
            c.setDetalle("No se pudo generar el B17: " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName())
                    + " (sin estructura B17, sin mayorización o sin cuentas asignadas). El control no puede darse por bueno sin el archivo.");
        }
        return c;
    }

    /** Codigo del grupo de nivel 1 en el archivo: el del rubro 250, sin puntos (el B17 los escribe pegados); nulo si no esta configurado. */
    private String grupo(int detalle) {
        String v = parametroContableService.valor(detalle);
        return v == null ? null : v.trim().replace(".", "");
    }
}
