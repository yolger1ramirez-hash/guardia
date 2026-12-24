package com.yolger.guardia.entity;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class GuardiaIA {
	private static final HttpClient CLIENTE_HTTP = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(6))
		.build();

	private static final String URL_GROQ = "https://" + "api." + "groq.com" + "/openai/v1/chat/completions";
	private static final String URL_GEMINI = "https://" + "generativelanguage." + "googleapis.com" + "/v1beta/models/gemini-2.5-flash:generateContent?key=";

	private static final Map<UUID, List<String>> HISTORIAL_CHARLA = new ConcurrentHashMap<>();
	private static final Pattern PATRON_ACCION = Pattern.compile("^\\[ACCION:([A-Z0-9_]+)\\]\\s*");
	private static String claveGeminiCache = "";
	private static String claveGroqCache = "";
	private static long ultimaLecturaConfig = 0;

	public static void recargarClavesSiNecesario() {
		long ahora = System.currentTimeMillis();
		if ((ahora - ultimaLecturaConfig) < 10000) return;
		ultimaLecturaConfig = ahora;

		String gemini = "";
		String groq = "";
		try {
			Path configDir = FabricLoader.getInstance().getConfigDir();
			Path archivo = configDir.resolve("guardia_ia.txt");
			if (!Files.exists(archivo)) {
				String plantilla = """
					# Pega tus API Keys gratuitas abajo (puedes poner una o las dos):
					API_KEY_GEMINI=PEGA_TU_CLAVE_GEMINI_AQUI
					API_KEY_GROQ=PEGA_TU_CLAVE_GROQ_AQUI
					""";
				Files.writeString(archivo, plantilla, StandardCharsets.UTF_8);
				claveGeminiCache = "";
				claveGroqCache = "";
				return;
			}
			List<String> lineas = Files.readAllLines(archivo, StandardCharsets.UTF_8);
			for (String linea : lineas) {
				String l = linea.trim();
				if (l.startsWith("API_KEY_GEMINI=")) {
					String v = l.substring("API_KEY_GEMINI=".length()).trim();
					if (!v.isEmpty() && !v.startsWith("PEGA_TU_CLAVE")) gemini = v;
				} else if (l.startsWith("API_KEY_GROQ=")) {
					String v = l.substring("API_KEY_GROQ=".length()).trim();
					if (!v.isEmpty() && !v.startsWith("PEGA_TU_CLAVE")) groq = v;
				} else if (l.startsWith("API_KEY=")) {
					String v = l.substring("API_KEY=".length()).trim();
					if (!v.isEmpty() && !v.startsWith("PEGA_TU_CLAVE")) {
						if (v.startsWith("gsk_")) groq = v;
						else gemini = v;
					}
				}
			}
		} catch (Exception ignored) {}

		claveGeminiCache = gemini;
		claveGroqCache = groq;
	}

	public static boolean tieneIAExternaActiva() {
		recargarClavesSiNecesario();
		return !claveGeminiCache.isEmpty() || !claveGroqCache.isEmpty();
	}

	public static void responderConIAAsync(AldeanoGuardiaEntity guardia, ServerPlayer jugador, String mensajeJugador, String contextoVivo, Runnable respaldoOffline) {
		recargarClavesSiNecesario();
		final String keyGemini = claveGeminiCache;
		final String keyGroq = claveGroqCache;

		if (keyGemini.isEmpty() && keyGroq.isEmpty()) {
			respaldoOffline.run();
			return;
		}

		MinecraftServer servidor = jugador.level().getServer();
		if (servidor == null) {
			respaldoOffline.run();
			return;
		}

		UUID idGuardia = guardia.getUUID();
		String nombreCorto = guardia.getNombreCorto();
		String nombreJugador = jugador.getName().getString();

		List<String> historial = HISTORIAL_CHARLA.computeIfAbsent(idGuardia, k -> new ArrayList<>());
		String memoriaReciente;
		synchronized (historial) {
			memoriaReciente = String.join(" | ", historial);
		}

		String promptSistema = "Eres " + nombreCorto + ", un guardia leal en Minecraft dentro del escuadron de " + nombreJugador + ". "
			+ "Responde en español natural, directo, amistoso y en personaje (sin markdown). Si es una charla rapida responde breve, pero si te piden una explicacion o historia puedes extenderte todo lo necesario. "
			+ "Si el jugador te pide realizar una accion fisica aunque use otras palabras o sinónimos, inicia tu respuesta EXACTAMENTE con una de estas etiquetas ocultas seguida de un espacio: "
			+ "[ACCION:VEN] (si pide acercarse o ir con el), "
			+ "[ACCION:SEGUIR] (si pide escoltar o seguir), "
			+ "[ACCION:PARAR] (si pide detenerse o quedarse quieto), "
			+ "[ACCION:PATRULLAR] (si pide vigilar o hacer ronda), "
			+ "[ACCION:FORMAR] (si pide ponerse en fila o formacion), "
			+ "[ACCION:MINAR_TODO_0] (si pide minar en general; puedes cambiar TODO por DIAMANTE, HIERRO, ORO, CARBON o PIEDRA, y 0 por la cantidad pedida, ej: [ACCION:MINAR_DIAMANTE_10]), "
			+ "[ACCION:TALAR_0] (si pide cortar madera o arboles; cambia 0 por la cantidad si dice un numero). "
			+ "Si solo esta charlando o preguntando algo, NO pongas ninguna etiqueta. "
			+ "Estado actual tuyo: " + contextoVivo + ". "
			+ (memoriaReciente.isEmpty() ? "" : "Conversacion reciente: " + memoriaReciente);

		CompletableFuture.runAsync(() -> {
			try {
				String respuestaTexto = null;
				if (!keyGemini.isEmpty()) {
					respuestaTexto = consultarGemini(keyGemini, promptSistema, mensajeJugador);
				}
				if ((respuestaTexto == null || respuestaTexto.isBlank()) && !keyGroq.isEmpty()) {
					respuestaTexto = consultarGroq(keyGroq, promptSistema, mensajeJugador);
				}

				if (respuestaTexto != null && !respuestaTexto.isBlank()) {
					String limpia = respuestaTexto.replace("\n", " ").replace("\r", " ").trim();
					String accionDetectada = null;

					Matcher matcher = PATRON_ACCION.matcher(limpia);
					if (matcher.find()) {
						accionDetectada = matcher.group(1);
						limpia = limpia.substring(matcher.end()).trim();
					}

					final String textoFinal = limpia;
					final String accionFinal = accionDetectada;

					synchronized (historial) {
						historial.add(nombreJugador + ": " + mensajeJugador);
						historial.add("Yo: " + textoFinal);
						while (historial.size() > 6) {
							historial.remove(0);
						}
					}

					servidor.execute(() -> {
						if (accionFinal != null && guardia.isAlive()) {
							guardia.aplicarAccionDesdeIA(jugador, accionFinal);
						}
						if (jugador.isAlive() && !textoFinal.isEmpty()) {
							jugador.displayClientMessage(Component.literal("§b[" + nombreCorto + "]: §f" + textoFinal), false);
						}
					});
					return;
				}
			} catch (Exception ignored) {}

			servidor.execute(respaldoOffline);
		});
	}

	private static String consultarGroq(String apiKey, String sistema, String usuario) throws Exception {
		JsonObject body = new JsonObject();
		body.addProperty("model", "llama-3.1-8b-instant");
		body.addProperty("temperature", 0.65);
		body.addProperty("max_tokens", 1000);

		JsonArray messages = new JsonArray();
		JsonObject sysMsg = new JsonObject();
		sysMsg.addProperty("role", "system");
		sysMsg.addProperty("content", sistema);
		messages.add(sysMsg);

		JsonObject userMsg = new JsonObject();
		userMsg.addProperty("role", "user");
		userMsg.addProperty("content", usuario);
		messages.add(userMsg);

		body.add("messages", messages);

		HttpRequest req = HttpRequest.newBuilder()
			.uri(URI.create(URL_GROQ))
			.timeout(Duration.ofSeconds(8))
			.header("Content-Type", "application/json")
			.header("Authorization", "Bearer " + apiKey)
			.POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
			.build();

		HttpResponse<String> res = CLIENTE_HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		if (res.statusCode() != 200) return null;

		JsonObject json = JsonParser.parseString(res.body()).getAsJsonObject();
		return json.getAsJsonArray("choices")
			.get(0).getAsJsonObject()
			.getAsJsonObject("message")
			.get("content").getAsString();
	}

	private static String consultarGemini(String apiKey, String sistema, String usuario) throws Exception {
		JsonObject body = new JsonObject();
		JsonArray contents = new JsonArray();
		JsonObject content = new JsonObject();
		JsonArray parts = new JsonArray();
		JsonObject part = new JsonObject();
		part.addProperty("text", sistema + "\n\nMensaje de " + usuario);
		parts.add(part);
		content.add("parts", parts);
		contents.add(content);
		body.add("contents", contents);

		HttpRequest req = HttpRequest.newBuilder()
			.uri(URI.create(URL_GEMINI + apiKey))
			.timeout(Duration.ofSeconds(8))
			.header("Content-Type", "application/json")
			.POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
			.build();

		HttpResponse<String> res = CLIENTE_HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		if (res.statusCode() != 200) return null;

		JsonObject json = JsonParser.parseString(res.body()).getAsJsonObject();
		return json.getAsJsonArray("candidates")
			.get(0).getAsJsonObject()
			.getAsJsonObject("content")
			.getAsJsonArray("parts")
			.get(0).getAsJsonObject()
			.get("text").getAsString();
	}
}
