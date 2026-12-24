"""Dibuja las cuerdas de lana de chasqui con Blender: hilo por hilo, con torsión, pelusa y luz de estudio.

Uso: python quipu.py piezas|portada|icono carpeta [ancho]
"""

import math
import sys
from pathlib import Path

import bpy
import numpy as np

RNG = np.random.default_rng(1532)
CORD = 1.0  # radio de la cuerda de dos cabos
PERIOD = 5.2  # largo de una vuelta completa de la torsión
FIBERS = 15  # hilos en cada cabo
COLORS = {
    "alergias": "#B5123A",
    "medicinas": "#123F94",
    "problemas": "#5E3417",
    "examenes": "#6B2F92",
    "vacunas": "#12714A",
    "principal": "#EFE6D2",
}


def linear(hex_color):
    c = np.array([int(hex_color[i : i + 2], 16) / 255 for i in (1, 3, 5)])
    return tuple(np.where(c <= 0.04045, c / 12.92, ((c + 0.055) / 1.055) ** 2.4)) + (1.0,)


def frames(path):
    """Marco que acompaña a la cuerda sin girar de golpe en las curvas."""
    tangent = np.gradient(path, axis=0)
    tangent /= np.linalg.norm(tangent, axis=1, keepdims=True)
    normal = np.zeros_like(path)
    seed = np.array([0.0, 1.0, 0.0]) if abs(tangent[0][1]) < 0.9 else np.array([1.0, 0.0, 0.0])
    normal[0] = np.cross(tangent[0], np.cross(seed, tangent[0]))
    normal[0] /= np.linalg.norm(normal[0])
    for i in range(1, len(path)):
        n = normal[i - 1] - tangent[i] * np.dot(normal[i - 1], tangent[i])
        normal[i] = n / np.linalg.norm(n)
    return tangent, normal, np.cross(tangent, normal)


def ply(path, radius=CORD, period=PERIOD, phase=0.0, fibers=FIBERS):
    """Dos cabos torcidos, cada uno hecho de hilos torcidos al revés, como la lana hilada a mano."""
    _, normal, binormal = frames(path)
    s = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(path, axis=0), axis=1))])
    out = []
    strand = radius * 0.52
    for k in range(2):
        a = 2 * math.pi * s / period + math.pi * k + phase
        center = path + strand * (np.cos(a)[:, None] * normal + np.sin(a)[:, None] * binormal)
        for ring, count in ((0.84, fibers), (0.45, fibers // 2)):
            for j in range(count):
                wobble = 1 + 0.07 * np.sin(s * RNG.uniform(0.8, 2.2) + RNG.uniform(0, 6.28))
                b = 2 * math.pi * j / count - 2 * math.pi * s / (period * 0.5) + RNG.normal(0, 0.12)
                out.append(
                    center
                    + strand * ring * wobble[:, None] * (np.cos(b)[:, None] * normal + np.sin(b)[:, None] * binormal)
                )
    return out


def fuzz(path, amount, radius=CORD):
    """Pelos sueltos: sin ellos la cuerda parece plástico."""
    tangent, normal, binormal = frames(path)
    hairs = []
    for _ in range(amount):
        i = RNG.integers(0, len(path))
        a = RNG.uniform(0, 2 * math.pi)
        out = math.cos(a) * normal[i] + math.sin(a) * binormal[i]
        around = -math.sin(a) * normal[i] + math.cos(a) * binormal[i]
        t = np.linspace(0, 1, 7)[:, None]
        length = RNG.gamma(2.2, 0.17) * radius
        bend = RNG.normal(0, 0.75, 3)
        direction = out * RNG.uniform(0.15, 0.8) + around * RNG.normal(0, 0.9) + tangent[i] * RNG.normal(0, 0.9)
        hairs.append(path[i] + out * radius * 0.9 + length * (direction * t + bend * t * t * 0.5))
    return hairs


def line(a, b, step=0.09):
    n = max(8, int(np.linalg.norm(np.subtract(b, a)) / step))
    return np.linspace(a, b, n)


def coil(center, turns=3, radius=1.62, pitch=1.72, tilt=0.16):
    t = np.linspace(-0.05, turns + 0.05, int(turns * 90))
    a = 2 * math.pi * t + math.pi / 2
    x, y, z = radius * np.cos(a), radius * np.sin(a), (t - turns / 2) * -pitch
    z = z + x * math.tan(tilt)
    # Empieza y termina detrás de la cuerda, así que las puntas no se ven.
    ends = np.clip(np.minimum(t + 0.05, turns + 0.05 - t) / 0.2, 0, 1)
    return np.stack([center[0] + x * (0.5 + 0.5 * ends), center[1] + y * (0.5 + 0.5 * ends), center[2] + z], axis=1)


def material(name, color):
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nodes, links = mat.node_tree.nodes, mat.node_tree.links
    bsdf = nodes["Principled BSDF"]
    info = nodes.new("ShaderNodeHairInfo")
    hsv = nodes.new("ShaderNodeHueSaturation")
    hsv.inputs["Color"].default_value = linear(color)
    value = nodes.new("ShaderNodeMapRange")
    value.inputs["To Min"].default_value, value.inputs["To Max"].default_value = 0.72, 1.32
    links.new(info.outputs["Random"], value.inputs["Value"])
    links.new(value.outputs["Result"], hsv.inputs["Value"])
    links.new(hsv.outputs["Color"], bsdf.inputs["Base Color"])
    bsdf.inputs["Roughness"].default_value = 0.78
    bsdf.inputs["Specular IOR Level"].default_value = 0.22
    bsdf.inputs["Sheen Weight"].default_value = 0.35
    bsdf.inputs["Sheen Roughness"].default_value = 0.45
    return mat


def add_threads(name, threads, radii, mat):
    data = bpy.data.hair_curves.new(name)
    data.add_curves([len(t) for t in threads])
    data.attributes["position"].data.foreach_set("vector", np.concatenate(threads).astype(np.float32).ravel())
    radius = data.attributes.get("radius") or data.attributes.new("radius", "FLOAT", "POINT")
    radius.data.foreach_set(
        "value", np.concatenate([np.full(len(t), r) for t, r in zip(threads, radii, strict=True)]).astype(np.float32)
    )
    obj = bpy.data.objects.new(name, data)
    obj.data.materials.append(mat)
    bpy.context.collection.objects.link(obj)
    return obj


def cord(name, paths, mat, hair=26, scale=1.0):
    """[paths] son tramos de la misma lana; [hair] es la cantidad de pelos por unidad de largo."""
    threads, radii = [], []
    for path in paths:
        made = ply(path, CORD * scale, PERIOD * scale)
        threads += made
        radii += [0.115 * scale] * len(made)
        length = np.linalg.norm(np.diff(path, axis=0), axis=1).sum()
        loose = fuzz(path, int(length * hair / scale), CORD * scale)
        threads += loose
        radii += [0.012 * max(scale, 0.8)] * len(loose)
    return add_threads(name, threads, radii, mat)


def scene(width, height, samples):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    s = bpy.context.scene
    s.render.engine = "CYCLES"
    s.cycles.device = "CPU"
    s.cycles.samples = samples
    s.cycles.use_denoising = True
    s.cycles.max_bounces = 5
    s.cycles_curves.shape = "THICK"
    s.render.film_transparent = True
    s.render.resolution_x, s.render.resolution_y = width, height
    s.render.image_settings.file_format = "PNG"
    s.render.image_settings.color_mode = "RGBA"
    s.view_settings.view_transform = "Standard"
    world = bpy.data.worlds.new("w")
    s.world = world
    world.use_nodes = True
    world.node_tree.nodes["Background"].inputs[0].default_value = (1, 0.97, 0.92, 1)
    world.node_tree.nodes["Background"].inputs[1].default_value = 0.42
    return s


def light(location, target, power, size, color=(1, 1, 1)):
    data = bpy.data.lights.new("l", "AREA")
    data.energy, data.size, data.color = power, size, color
    obj = bpy.data.objects.new("l", data)
    bpy.context.collection.objects.link(obj)
    aim(obj, location, target)


def aim(obj, location, target):
    from mathutils import Vector

    obj.location = location
    obj.rotation_euler = (Vector(target) - Vector(location)).to_track_quat("-Z", "Y").to_euler()


def camera(s, location, target, ortho=None, lens=70, focus=None, fstop=4.0):
    data = bpy.data.cameras.new("c")
    if ortho:
        data.type, data.ortho_scale = "ORTHO", ortho
    else:
        data.lens = lens
        if focus:
            data.dof.use_dof, data.dof.focus_distance, data.dof.aperture_fstop = True, focus, fstop
    obj = bpy.data.objects.new("c", data)
    bpy.context.collection.objects.link(obj)
    aim(obj, location, target)
    s.camera = obj


def save(s, path):
    s.render.filepath = str(path)
    bpy.ops.render.render(write_still=True)


def pieces(out, unit):
    """Piezas sueltas para armar un quipu en la app y en la web: tramo que se repite, nudo y punta."""

    def shoot(name, w, h, build, color):
        s = scene(int(w * unit), int(h * unit), int(sys.argv[4]) if len(sys.argv) > 4 else 64)
        build(material("m", color))
        light((-14, -20, 12), (0, 0, 0), 3600, 9)
        light((16, -14, -4), (0, 0, 0), 900, 12)
        camera(s, (0, -40, 0), (0, 0, 0), ortho=max(w, h))
        save(s, out / f"{name}.png")

    def straight(mat):
        # La pelusa se repite igual en cada vuelta para que el tramo no muestre costuras.
        one = line((0, 0, -PERIOD / 2), (0, 0, PERIOD / 2))
        loose = fuzz(one, 90)
        copies = [h + np.array([0, 0, k * PERIOD]) for k in (-2, -1, 0, 1, 2) for h in loose]
        state = RNG.bit_generator.state
        threads = []
        for k in range(-2, 3):
            RNG.bit_generator.state = state
            threads += ply(one + np.array([0, 0, k * PERIOD]))
        add_threads("t", threads + copies, [0.115] * len(threads) + [0.012] * len(copies), mat)

    def knot(mat):
        cord("k", [coil((0, 0, 0))], mat, hair=16)

    def end(mat):
        # Empieza con el mismo giro con que termina el tramo, para que la unión no se note.
        path = line((0, 0, 0.6), (0, 0, 3.4 + PERIOD))
        turns = (3.4 - 0.6) / PERIOD
        threads = ply(path, phase=-2 * math.pi * turns)
        loose = fuzz(path, 90)
        add_threads("e", threads + loose, [0.115] * len(threads) + [0.012] * len(loose), mat)
        strands = []
        for _ in range(130):
            a, r = RNG.uniform(0, 6.28), RNG.uniform(0, 0.75)
            t = np.linspace(0, 1, 14)[:, None]
            spread = np.array([math.cos(a), math.sin(a), 0]) * RNG.uniform(0.2, 1.5)
            fall = np.array([0, 0, -RNG.uniform(1.6, 3.4)])
            start = np.array([math.cos(a) * r, math.sin(a) * r, 0.9])
            strands.append(start + spread * t**1.6 + fall * t + RNG.normal(0, 0.25, 3) * np.sin(t * 5))
        add_threads("f", strands, [0.07] * len(strands), mat)

    for name, color in COLORS.items():
        if name == "principal":
            continue
        shoot(f"{name}-tramo", 5, PERIOD, straight, color)
        shoot(f"{name}-nudo", 7.4, 7.8, knot, color)
        shoot(f"{name}-punta", 5, 6.8, end, color)
    shoot("principal-tramo", 5, PERIOD, straight, COLORS["principal"])


def cover(out, width):
    """Portada: cinco cuerdas atadas a la principal, con los nudos de la paciente ficticia."""
    height = int(width * 0.62)
    s = scene(width, height, int(sys.argv[4]) if len(sys.argv) > 4 else 72)
    xs = np.linspace(-66, 66, 1000)

    def sag(x):
        return 22.5 + 0.0016 * (x - 14) ** 2 + 0.3 * np.sin(x * 0.21)

    main = np.stack([xs, np.zeros_like(xs), sag(xs)], axis=1)
    cord("main", [main], material("principal", COLORS["principal"]), hair=16, scale=1.6)
    places = [
        (-2.5, "alergias", 2, 29),
        (9.0, "medicinas", 4, 47),
        (20.5, "problemas", 3, 36),
        (31.5, "examenes", 3, 41),
        (42.0, "vacunas", 2, 26),
    ]
    for x, name, knots, length in places:
        mat = material(name, COLORS[name])
        top = float(sag(x))
        sway = RNG.uniform(-0.5, 0.5)
        z = np.linspace(top - 1.6, top - length, int(length / 0.09))
        depth = (top - z) / length
        body = np.stack(
            [x + sway * np.sin(depth * 3.4) + 0.9 * sway * depth, -1.9 * (1 - depth) ** 6 - 0.2 * depth, z], axis=1
        )
        # Lazada alrededor de la cuerda principal.
        a = np.linspace(-0.5 * math.pi, 1.5 * math.pi, 150)
        loops = []
        for side in (-1.05, 1.05):
            loops.append(np.stack([x + side + 0.25 * np.sin(a), 2.7 * np.cos(a) * 0.98, top + 2.7 * np.sin(a)], axis=1))
        parts = [body, *loops]
        for k in range(knots):
            at = 8.2 + k * 9.4 + RNG.uniform(-0.6, 0.6)
            i = int(np.argmin(np.abs(z - (top - at))))
            parts.append(coil(body[i], turns=[4, 3, 3, 4, 3, 3][(k + knots) % 6], tilt=RNG.uniform(0.08, 0.22)))
        cord(name, parts, mat, hair=30)
        frayed = []
        tip = body[-1]
        for _ in range(150):
            b, r = RNG.uniform(0, 6.28), RNG.uniform(0, 0.8)
            t = np.linspace(0, 1, 14)[:, None]
            frayed.append(
                tip
                + np.array([math.cos(b) * r, math.sin(b) * r, 0.5])
                + np.array([math.cos(b), math.sin(b), 0]) * RNG.uniform(0.2, 1.5) * t**1.6
                + np.array([0, 0, -RNG.uniform(1.6, 3.6)]) * t
                + RNG.normal(0, 0.25, 3) * np.sin(t * 5)
            )
        add_threads(name + "f", frayed, [0.07] * len(frayed), mat)
    bpy.ops.mesh.primitive_plane_add(size=400, location=(0, 16, 0), rotation=(math.pi / 2, 0, 0))
    wall = bpy.context.object
    wall.is_shadow_catcher = True
    light((-46, -60, 52), (10, 0, 0), 66000, 26, (1, 0.96, 0.9))
    light((60, -50, -6), (10, 0, 0), 12000, 40, (0.88, 0.93, 1))
    camera(s, (0, -150, -4), (0, 0, -1.5), lens=50, focus=150, fstop=0.5)
    save(s, out / "portada.png")


def icon(out, width):
    """Ícono: una cuerda roja con un nudo, para ponerla sobre el amarillo de fondo."""
    s = scene(width, width, int(sys.argv[4]) if len(sys.argv) > 4 else 96)
    mat = material("m", COLORS["alergias"])
    cord("i", [line((0, 0, -16), (0, 0, 16)), coil((0, 0, 0), turns=4, radius=1.7)], mat, hair=30)
    light((-14, -20, 12), (0, 0, 0), 3600, 9)
    light((16, -14, -4), (0, 0, 0), 900, 12)
    camera(s, (0, -40, 0), (0, 0, 0), ortho=15)
    save(s, out / "icono.png")


if __name__ == "__main__":
    what, folder = sys.argv[1], Path(sys.argv[2])
    folder.mkdir(parents=True, exist_ok=True)
    if what == "piezas":
        pieces(folder, int(sys.argv[3]) if len(sys.argv) > 3 else 40)
    elif what == "icono":
        icon(folder, int(sys.argv[3]) if len(sys.argv) > 3 else 1024)
    else:
        cover(folder, int(sys.argv[3]) if len(sys.argv) > 3 else 1800)
