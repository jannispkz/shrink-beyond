import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;

/**
 * Finds the specks of other stuff in the game's own textures. Run with:
 * java tools/Specks.java path/to/minecraft-client.jar
 *
 * A pebble is a grey texel in a texture that is otherwise brown, like the stones in dirt. A fleck of ore is a texel of
 * an ore with a colour that the rock around it does not have. Which blocks to look at is read from the game's own tags,
 * and which texture is on which side from their models. The results are written to pebbles.json and ores.json in
 * src/main/resources/data/shrinkbeyond.
 */
public final class Specks {
	private static final int SIZE = 16;
	private static final String[] FACES = {"up", "down", "north", "south", "west", "east"};
	private static final String DATA = "src/main/resources/data/shrinkbeyond/";
	private static final String[] ORE_TAGS = {"coal", "iron", "copper", "gold", "redstone", "emerald", "lapis", "diamond"};

	private final ZipFile jar;

	private Specks(ZipFile jar) {
		this.jar = jar;
	}

	public static void main(String[] args) throws IOException {
		try (ZipFile jar = new ZipFile(args[0])) {
			Specks specks = new Specks(jar);
			write("pebbles.json", specks.pebbles());
			write("ores.json", specks.ores());
		}
	}

	private static void write(String file, String json) throws IOException {
		Path out = Path.of(DATA + file);
		Files.writeString(out, json);
		System.out.println("Wrote " + out);
	}

	/** The texels of the ores that are ore and not the rock around it. */
	private String ores() throws IOException {
		List<String> ores = new ArrayList<>();
		for (String tag : ORE_TAGS) {
			ores.addAll(strings(json("data/minecraft/tags/block/" + tag + "_ores.json").get("values")));
		}
		// The only ore without a tag of its own.
		ores.add("minecraft:nether_quartz_ore");

		Map<String, List<Integer>> textures = new TreeMap<>();
		Map<String, String> blocks = new TreeMap<>();
		for (String block : ores) {
			String name = path(block);
			Model model = resolve(modelOf(firstVariant(json("assets/minecraft/blockstates/" + name + ".json"))));
			String texture = model.textureOf(0, "north");
			for (String face : FACES) {
				if (!texture.equals(model.textureOf(0, face))) {
					throw new IllegalStateException(block + " has different sides, which this does not handle yet");
				}
			}
			String host = name.startsWith("deepslate_") ? "deepslate" : name.startsWith("nether_") ? "netherrack" : "stone";
			textures.put(texture, flecks(texture, "minecraft:block/" + host));
			blocks.put(block, "{\"host\": \"minecraft:" + host + "\", \"texture\": \"" + texture + "\"}");
			System.out.println(block + ": " + textures.get(texture).size() + " texels of ore");
		}

		StringBuilder out = new StringBuilder("{\n\t\"textures\": {\n");
		out.append(String.join(",\n", textures.entrySet().stream().map(e -> "\t\t\"" + e.getKey() + "\": " + e.getValue()).toList()));
		out.append("\n\t},\n\t\"blocks\": {\n");
		out.append(String.join(",\n", blocks.entrySet().stream().map(e -> "\t\t\"" + e.getKey() + "\": " + e.getValue()).toList()));
		return out.append("\n\t}\n}\n").toString();
	}

	/**
	 * The texels of an ore whose colour is clearly not one of the rock's. Dark ore in dark rock has too few of those, so
	 * there any other colour counts.
	 */
	private List<Integer> flecks(String ore, String rock) throws IOException {
		List<Integer> clear = differing(image(ore), image(rock), 20);
		return clear.size() >= 32 ? clear : differing(image(ore), image(rock), 0);
	}

	private static List<Integer> differing(BufferedImage ore, BufferedImage rock, int by) {
		List<Integer> texels = new ArrayList<>();
		for (int i = 0; i < SIZE * SIZE; i++) {
			int colour = ore.getRGB(i % SIZE, i / SIZE);
			boolean found = true;
			for (int j = 0; j < SIZE * SIZE && found; j++) {
				int other = rock.getRGB(j % SIZE, j / SIZE);
				int red = (colour >> 16 & 255) - (other >> 16 & 255);
				int green = (colour >> 8 & 255) - (other >> 8 & 255);
				int blue = (colour & 255) - (other & 255);
				found = red * red + green * green + blue * blue > by * by;
			}
			if (found) {
				texels.add(i);
			}
		}
		return texels;
	}

	private String pebbles() throws IOException {
		Map<String, List<Integer>> textures = new TreeMap<>();
		Map<String, Map<String, List<Integer>>> blocks = new TreeMap<>();

		for (String block : strings(json("data/minecraft/tags/block/dirt.json").get("values"))) {
			String name = block.substring(block.indexOf(':') + 1);
			Object variant = firstVariant(json("assets/minecraft/blockstates/" + name + ".json"));
			if (variant == null) {
				continue;
			}
			// Blocks like dirt are turned a random quarter at every spot, which moves the pebbles on top and below.
			boolean turns = variant instanceof List<?> list && list.size() == 4;
			Model resolved = resolve(modelOf(variant));
			if (resolved.elements.isEmpty() || !isFullCube(resolved.elements.get(0))) {
				System.out.println("Skipped " + block + ": not a full cube");
				continue;
			}

			Map<String, List<Integer>> faces = new LinkedHashMap<>();
			for (String face : FACES) {
				List<Integer> hidden = new ArrayList<>();
				String texture = resolved.textureOf(0, face);
				if (texture == null) {
					continue;
				}
				// What a later layer draws on top, like the green edge of grass, hides what is under it.
				for (int element = 1; element < resolved.elements.size(); element++) {
					String over = resolved.textureOf(element, face);
					if (over != null) {
						BufferedImage image = image(over);
						for (int i = 0; i < SIZE * SIZE; i++) {
							if (image.getRGB(i % SIZE, i / SIZE) >>> 24 > 0) {
								hidden.add(i);
							}
						}
					}
				}
				List<Integer> pebbles = stones(texture);
				if (!pebbles.isEmpty()) {
					textures.put(texture, pebbles);
				}
				List<Integer> seen = new ArrayList<>(pebbles);
				seen.removeAll(hidden);
				faces.put(face, seen);
			}

			Map<String, List<Integer>> sides = new LinkedHashMap<>();
			for (String side : new String[] {"north", "south", "west", "east"}) {
				if (!faces.getOrDefault(side, List.of()).equals(faces.getOrDefault("north", List.of()))) {
					throw new IllegalStateException(block + " has different sides, which this does not handle yet");
				}
			}
			putIfAny(sides, "up", faces.get("up"));
			putIfAny(sides, "down", faces.get("down"));
			putIfAny(sides, "side", faces.get("north"));
			if (!sides.isEmpty()) {
				if (turns) {
					sides.put("turns", List.of(1));
				}
				blocks.put(block, sides);
				System.out.println(block + ": " + sides);
			}
		}

		StringBuilder out = new StringBuilder("{\n\t\"textures\": {\n");
		out.append(String.join(",\n", textures.entrySet().stream().map(e -> "\t\t\"" + e.getKey() + "\": " + e.getValue()).toList()));
		out.append("\n\t},\n\t\"blocks\": {\n");
		out.append(String.join(",\n", blocks.entrySet().stream().map(e -> {
			List<String> parts = new ArrayList<>();
			e.getValue().forEach((face, list) -> parts.add("\"" + face + "\": " + (face.equals("turns") ? "true" : list)));
			return "\t\t\"" + e.getKey() + "\": {" + String.join(", ", parts) + "}";
		}).toList()));
		return out.append("\n\t}\n}\n").toString();
	}

	private static void putIfAny(Map<String, List<Integer>> map, String key, List<Integer> list) {
		if (list != null && !list.isEmpty()) {
			map.put(key, list);
		}
	}

	/** The texels of this texture that are grey stones in earth. Numbered from the top left, row by row. */
	private List<Integer> stones(String texture) throws IOException {
		BufferedImage image = image(texture);
		if (image.getWidth() != SIZE || image.getHeight() != SIZE) {
			return List.of();
		}
		List<Integer> grey = new ArrayList<>();
		double saturation = 0;
		int earth = 0;
		for (int i = 0; i < SIZE * SIZE; i++) {
			int argb = image.getRGB(i % SIZE, i / SIZE);
			int red = argb >> 16 & 255;
			int green = argb >> 8 & 255;
			int blue = argb & 255;
			int max = Math.max(red, Math.max(green, blue));
			int min = Math.min(red, Math.min(green, blue));
			if (argb >>> 24 < 200) {
				continue;
			}
			// Neutral grey, not too dark (which is shade, not stone) and not too light (which is snow or sand).
			if (max - min <= 2 && max >= 0x50 && max <= 0xB0) {
				grey.add(i);
			} else {
				saturation += max == 0 ? 0 : (max - min) / (double) max;
				earth++;
			}
		}
		boolean isEarth = earth > 0 && saturation / earth >= 0.35;
		return isEarth && grey.size() <= 16 ? grey : List.of();
	}

	private BufferedImage image(String texture) throws IOException {
		String path = "assets/" + namespace(texture) + "/textures/" + path(texture) + ".png";
		try (InputStream in = this.jar.getInputStream(this.jar.getEntry(path))) {
			BufferedImage image = ImageIO.read(in);
			return image.getColorModel().getColorSpace().getNumComponents() == 1 ? greys(image) : image;
		}
	}

	/** Reading the colours of a grey picture the usual way makes it much lighter than the game shows it. */
	private static BufferedImage greys(BufferedImage image) {
		BufferedImage out = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
		int most = (1 << image.getColorModel().getComponentSize(0)) - 1;
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				int value = image.getRaster().getSample(x, y, 0) * 255 / most;
				out.setRGB(x, y, 0xFF000000 | value << 16 | value << 8 | value);
			}
		}
		return out;
	}

	private static String namespace(String id) {
		return id.contains(":") ? id.substring(0, id.indexOf(':')) : "minecraft";
	}

	private static String path(String id) {
		return id.substring(id.indexOf(':') + 1);
	}

	private static String normal(String id) {
		return namespace(id) + ":" + path(id);
	}

	private static boolean isFullCube(Element element) {
		return element.from.equals(List.of(0.0, 0.0, 0.0)) && element.to.equals(List.of(16.0, 16.0, 16.0));
	}

	@SuppressWarnings("unchecked")
	private static String modelOf(Object variant) {
		Object one = variant instanceof List<?> list ? list.get(0) : variant;
		return (String) ((Map<String, Object>) one).get("model");
	}

	/** The first variant that is not the snowy one: one model, or a list of them to pick from at random. */
	private static Object firstVariant(Map<String, Object> blockstate) {
		@SuppressWarnings("unchecked")
		Map<String, Object> variants = (Map<String, Object>) blockstate.get("variants");
		if (variants == null) {
			return null;
		}
		for (Map.Entry<String, Object> entry : variants.entrySet()) {
			if (entry.getKey().contains("snowy=true")) {
				continue;
			}
			return entry.getValue();
		}
		return null;
	}

	private record Element(List<Double> from, List<Double> to, Map<String, String> faces) {
	}

	private static final class Model {
		final Map<String, String> textures = new LinkedHashMap<>();
		final List<Element> elements = new ArrayList<>();

		String textureOf(int element, String face) {
			String reference = this.elements.get(element).faces.get(face);
			for (int guard = 0; reference != null && reference.startsWith("#") && guard < 10; guard++) {
				reference = this.textures.get(reference.substring(1));
			}
			return reference == null || reference.startsWith("#") ? null : normal(reference);
		}
	}

	@SuppressWarnings("unchecked")
	private Model resolve(String name) throws IOException {
		Map<String, Object> json = json("assets/" + namespace(name) + "/models/" + path(name) + ".json");
		Model model = json.containsKey("parent") ? resolve((String) json.get("parent")) : new Model();
		if (json.containsKey("textures")) {
			((Map<String, String>) json.get("textures")).forEach(model.textures::put);
		}
		if (json.containsKey("elements")) {
			model.elements.clear();
			for (Object raw : (List<Object>) json.get("elements")) {
				Map<String, Object> element = (Map<String, Object>) raw;
				Map<String, String> faces = new LinkedHashMap<>();
				((Map<String, Map<String, Object>>) element.get("faces")).forEach((face, data) -> faces.put(face, (String) data.get("texture")));
				model.elements.add(new Element(numbers(element.get("from")), numbers(element.get("to")), faces));
			}
		}
		return model;
	}

	private static List<Double> numbers(Object list) {
		List<Double> numbers = new ArrayList<>();
		for (Object value : (List<?>) list) {
			numbers.add(((Number) value).doubleValue());
		}
		return numbers;
	}

	private static List<String> strings(Object list) {
		List<String> strings = new ArrayList<>();
		for (Object value : (List<?>) list) {
			strings.add((String) value);
		}
		return strings;
	}

	@SuppressWarnings("unchecked")
	private Map<String, Object> json(String path) throws IOException {
		ZipEntry entry = this.jar.getEntry(path);
		if (entry == null) {
			throw new IOException("Not in the jar: " + path);
		}
		try (InputStream in = this.jar.getInputStream(entry)) {
			return (Map<String, Object>) Json.parse(new String(in.readAllBytes()));
		}
	}

	/** Just enough JSON for the game's own files. */
	private static final class Json {
		private final String text;
		private int at;

		private Json(String text) {
			this.text = text;
		}

		static Object parse(String text) {
			return new Json(text).value();
		}

		private Object value() {
			this.skip();
			char c = this.text.charAt(this.at);
			if (c == '{') {
				this.at++;
				Map<String, Object> map = new LinkedHashMap<>();
				this.skip();
				if (this.text.charAt(this.at) == '}') {
					this.at++;
					return map;
				}
				while (true) {
					this.skip();
					String key = this.string();
					this.skip();
					this.at++;
					map.put(key, this.value());
					this.skip();
					if (this.text.charAt(this.at++) == '}') {
						return map;
					}
				}
			}
			if (c == '[') {
				this.at++;
				List<Object> list = new ArrayList<>();
				this.skip();
				if (this.text.charAt(this.at) == ']') {
					this.at++;
					return list;
				}
				while (true) {
					list.add(this.value());
					this.skip();
					if (this.text.charAt(this.at++) == ']') {
						return list;
					}
				}
			}
			if (c == '"') {
				return this.string();
			}
			int start = this.at;
			while (this.at < this.text.length() && ",]} \n\r\t".indexOf(this.text.charAt(this.at)) < 0) {
				this.at++;
			}
			String word = this.text.substring(start, this.at);
			return switch (word) {
				case "true" -> Boolean.TRUE;
				case "false" -> Boolean.FALSE;
				case "null" -> null;
				default -> Double.parseDouble(word);
			};
		}

		private String string() {
			this.at++;
			StringBuilder out = new StringBuilder();
			while (this.text.charAt(this.at) != '"') {
				char c = this.text.charAt(this.at++);
				out.append(c == '\\' ? this.text.charAt(this.at++) : c);
			}
			this.at++;
			return out.toString();
		}

		private void skip() {
			while (Character.isWhitespace(this.text.charAt(this.at))) {
				this.at++;
			}
		}
	}
}
