package org.gestionComercio.correo;

import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import lombok.extern.slf4j.Slf4j;
import org.gestionComercio.enums.SeguridadCorreo;
import org.gestionComercio.exception.BusinessException;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Properties;

/** Envía emails por SMTP, siempre por una conexión cifrada y verificando el servidor. */
@Slf4j
@Component
public class EnvioCorreo {

    private static final String ESPERA_MILISEGUNDOS = "10000";

    private final Properties adicionales;

    public EnvioCorreo() {
        this(new Properties());
    }

    /** Para los tests: propiedades de JavaMail que reemplazan a las de esta clase. */
    public EnvioCorreo(Properties adicionales) {
        this.adicionales = adicionales;
    }

    /** @throws BusinessException con el motivo, si no se puede conectar o rechaza la cuenta */
    public void probarConexion(CuentaCorreo cuenta) {
        try {
            sender(cuenta).testConnection();
        } catch (MessagingException ex) {
            throw problema(cuenta, ex, ex instanceof AuthenticationFailedException);
        }
    }

    /** @throws BusinessException con el motivo, si no se pudo enviar */
    public void enviar(CuentaCorreo cuenta, String destinatario, String asunto, String texto) {

        SimpleMailMessage mensaje = new SimpleMailMessage();
        mensaje.setFrom(cuenta.remitente());
        mensaje.setTo(destinatario);
        mensaje.setSubject(asunto);
        mensaje.setText(texto);

        try {
            sender(cuenta).send(mensaje);
        } catch (MailException ex) {
            throw problema(cuenta, ex, ex instanceof MailAuthenticationException);
        }
    }

    private BusinessException problema(CuentaCorreo cuenta, Exception ex, boolean rechazada) {

        // Sólo la causa técnica: ni el texto del mensaje ni la contraseña de la cuenta.
        log.warn("No se pudo usar el correo de {}: {}", cuenta, ex.getClass().getSimpleName());

        return new BusinessException(rechazada
                ? "El servidor de correo rechazó el usuario o la contraseña de la cuenta."
                : "No se pudo conectar con el servidor de correo o enviar el mensaje. "
                + "Puede ser que no haya internet.", ex);
    }

    private JavaMailSenderImpl sender(CuentaCorreo cuenta) {

        boolean ssl = cuenta.seguridad() == SeguridadCorreo.SSL;

        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(cuenta.servidor());
        sender.setPort(cuenta.puerto());
        sender.setUsername(cuenta.usuario());
        sender.setPassword(cuenta.clave());
        sender.setDefaultEncoding(StandardCharsets.UTF_8.name());

        Properties p = new Properties();
        p.setProperty("mail.smtp.auth", "true");
        p.setProperty("mail.smtp.ssl.enable", String.valueOf(ssl));
        p.setProperty("mail.smtp.starttls.enable", String.valueOf(!ssl));
        // Si el servidor no ofrece cifrado, no se manda la contraseña.
        p.setProperty("mail.smtp.starttls.required", String.valueOf(!ssl));
        p.setProperty("mail.smtp.ssl.checkserveridentity", "true");
        p.setProperty("mail.smtp.connectiontimeout", ESPERA_MILISEGUNDOS);
        p.setProperty("mail.smtp.timeout", ESPERA_MILISEGUNDOS);
        p.setProperty("mail.smtp.writetimeout", ESPERA_MILISEGUNDOS);
        p.putAll(adicionales);
        sender.setJavaMailProperties(p);

        return sender;
    }
}
