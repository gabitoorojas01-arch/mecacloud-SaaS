package com.mecacloud.backend.services;

import com.mecacloud.backend.models.DetalleOrden;
import com.mecacloud.backend.models.OrdenTrabajo;
import com.mecacloud.backend.repositories.DetalleOrdenRepository;
import com.mecacloud.backend.repositories.OrdenTrabajoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

@Service
public class FacturacionDianService {

    @Autowired
    private OrdenTrabajoRepository ordenTrabajoRepository;

    @Autowired
    private DetalleOrdenRepository detalleOrdenRepository;

    @Value("${dian.api.url:SANDBOX}")
    private String dianApiUrl;

    @Value("${dian.api.token:}")
    private String dianApiToken;

    @Transactional
    public Map<String, Object> emitirFacturaElectronica(Integer idOrden, Double valorManoObra) {
        OrdenTrabajo orden = ordenTrabajoRepository.findById(idOrden)
                .orElseThrow(() -> new RuntimeException("Orden de trabajo no encontrada"));

        if ("EMITIDA".equalsIgnoreCase(orden.getEstadoDian())) {
            throw new RuntimeException("Esta orden ya tiene la factura electrónica " + orden.getNumeroFacturaDian());
        }

        List<DetalleOrden> repuestos = detalleOrdenRepository.findByOrdenTrabajoIdOrden(idOrden);
        double subtotalRepuestos = repuestos.stream()
                .mapToDouble(d -> d.getCantidad() * d.getPrecioUnitario().doubleValue())
                .sum();

        double manoObra = (valorManoObra != null && valorManoObra > 0) ? valorManoObra : 0.0;
        double subtotal = subtotalRepuestos + manoObra;
        double iva = Math.round(subtotal * 0.19);
        double totalGeneral = subtotal + iva;

        String numeroFactura = "FE-" + (1000 + orden.getIdOrden());
        String cufeGenerado = generarCufeSha384(numeroFactura, orden.getVehiculo().getPlaca(), totalGeneral);

        String urlPdf = UriComponentsBuilder.newInstance()
                .scheme("https")
                .host("catalogo-vpfe.dian.gov.co")
                .path("/document/searchqr")
                .queryParam("documentkey", cufeGenerado)
                .build()
                .toUriString();

        orden.setNumeroFacturaDian(numeroFactura);
        orden.setCufe(cufeGenerado);
        orden.setUrlPdfDian(urlPdf);
        orden.setEstadoDian("EMITIDA");
        orden.setEstado("ENTREGADO");
        if (orden.getFechaEntrega() == null) {
            orden.setFechaEntrega(LocalDateTime.now());
        }
        ordenTrabajoRepository.save(orden);

        String telefono = orden.getVehiculo().getCliente().getTelefono();
        String linkWhatsapp = construirLinkWhatsapp(orden, totalGeneral, telefono);

        return Map.of(
                "orden", orden,
                "subtotal", subtotal,
                "iva", iva,
                "total", totalGeneral,
                "whatsappUrl", linkWhatsapp
        );
    }

    private String generarCufeSha384(String numFactura, String placa, double total) {
        try {
            String semilla = numFactura + "|" + placa + "|" + total + "|" + LocalDateTime.now();
            MessageDigest digest = MessageDigest.getInstance("SHA-384");
            byte[] hash = digest.digest(semilla.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            return "CUFE-SANDBOX-" + System.currentTimeMillis();
        }
    }

    private String construirLinkWhatsapp(OrdenTrabajo orden, double total, String telefonoRaw) {
        String tel = (telefonoRaw != null) ? telefonoRaw.replaceAll("\\D", "") : "";
        if (tel.length() == 10) tel = "57" + tel;

        String mensaje = String.format(
                "Hola *%s*, tu vehículo *%s %s (%s)* está listo. ✅%n" +
                "📄 *Factura Electrónica DIAN:* %s%n" +
                "💰 *Total (IVA incl.):* $%,.0f COP%n" +
                "🔐 *CUFE:* %s...%n" +
                "📥 *Consulta / Descarga DIAN:* %s",
                orden.getVehiculo().getCliente().getNombre(),
                orden.getVehiculo().getMarca(),
                orden.getVehiculo().getModelo(),
                orden.getVehiculo().getPlaca(),
                orden.getNumeroFacturaDian(),
                total,
                orden.getCufe().substring(0, 18),
                orden.getUrlPdfDian()
        );

        return UriComponentsBuilder.newInstance()
                .scheme("https")
                .host("web.whatsapp.com")
                .path("/send")
                .queryParam("phone", tel)
                .queryParam("text", mensaje)
                .build()
                .encode(StandardCharsets.UTF_8)
                .toUriString();
    }
}