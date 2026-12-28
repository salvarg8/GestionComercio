import org.gestionComercio.licencia.ClaveLicencia;
import org.gestionComercio.licencia.CodigoSoporte;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Herramienta interna: autoriza a un usuario que no puede ingresar (por ejemplo,
 * el único administrador, sin email) a elegir una contraseña nueva. Antes de
 * usarla hay que confirmar quién la pide: quien reciba el código entra como ese
 * usuario. Usa las clases de target/classes (mvn compile).
 *
 * <pre>
 * java -cp target/classes scripts/licencias/CodigoRecuperacion.java &lt;licencias-privada.key&gt; &lt;solicitud&gt; &lt;usuario&gt;
 * </pre>
 */
public class CodigoRecuperacion {

    public static void main(String[] args) throws Exception {

        if (args.length != 3) {
            System.out.println("Uso: <licencias-privada.key> <número de solicitud> <usuario>");
            return;
        }

        System.out.println("Confirme la identidad de quien lo pide antes de enviarle este código.");
        System.out.println("Sirve una sola vez, para el usuario \"" + args[2] + "\" y la solicitud " + args[1] + ":");
        System.out.println();
        System.out.println(CodigoSoporte.firmar(args[1], args[2],
                ClaveLicencia.leerClavePrivada(Files.readString(Path.of(args[0])))));
    }
}
