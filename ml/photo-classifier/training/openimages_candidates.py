"""Candidatos de Open Images V7 para arrancar el dataset del clasificador (puerta 0.1).

Open Images publica fotos de Flickr con licencia CC BY 2.0 y anotaciones de Google con CC BY 4.0.
Este script NO entrega un dataset listo: entrega candidatos pre-etiquetados para que una persona
los revise en review.html y exporte el CSV que lee prepare_dataset.py.

Pasos:

1. select: lee los CSV de metadatos (--meta-dir) y elige fotos por grupo:
   - exteriores: validación y prueba, con un auto dominante (cajas de Google);
   - detalle (odómetro, interior, motor, llantas): validación, prueba y, si se pasa
     train-pos.csv, entrenamiento; en entrenamiento se excluyen fotos con personas o placas,
     porque no hay cajas para difuminarlas;
   - OTHER: fotos sin vehículos y calles con autos lejanos.
   Escribe selection.csv y train-ids.txt (los ids de entrenamiento cuyos metadatos faltan).
2. fetch: descarga cada foto del bucket público de Open Images, aplica la rotación declarada,
   difumina placas y rostros con sus cajas, reduce el lado mayor a 1024 px y guarda JPEG sin
   metadatos, como el backend. Después sugiere la toma, escribe candidates.csv, ATTRIBUTION.csv,
   ATTRIBUTION.md y review.html.

Las reglas de sugerencia no deciden la etiqueta: proponen una toma exacta cuando las anotaciones
alcanzan, o las dos o tres tomas posibles para que la persona elija.

Las fotos de Open Images nunca van al conjunto dorado: son fotos de catálogo, no de celular en
Costa Rica. El CSV exportado deja split vacío y source=openimages.
"""

from __future__ import annotations

import argparse
import csv
import io
import json
import math
import random
import sys
import time
import urllib.error
import urllib.request
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor, as_completed
from dataclasses import dataclass, field
from pathlib import Path
from typing import Iterable, Sequence

from PIL import Image, ImageFilter

from service.labels import KNOWN_LABELS
from training.common import DEFAULT_SEED, write_json

CC_BY_2 = "https://creativecommons.org/licenses/by/2.0/"
IMAGE_URL = "https://open-images-dataset.s3.amazonaws.com/{subset}/{image_id}.jpg"
SOURCE = "openimages"
USER_AGENT = "motoria-photo-classifier-dataset/0.1"

# Clases de Open Images (MID -> nombre).
CAR = "/m/0k4j"
PLATE = "/m/01jfm_"
FACE = "/m/0dzct"
WHEEL = "/m/083wq"
TIRE = "/m/0h9mv"
OTHER_VEHICLES = {"/m/07r04", "/m/01bjv", "/m/0h2r6", "/m/04_sv", "/m/0pg52", "/m/012n7d", "/m/01lcw4"}
VEHICLE_ANY = {CAR, PLATE, WHEEL, TIRE, "/m/01prls", "/m/07yv9", "/m/012f08"} | OTHER_VEHICLES
BOX_LABELS = {CAR, PLATE, FACE, WHEEL, TIRE} | OTHER_VEHICLES

HEADLAMP = "/m/0263qm"
GRILLE = "/m/03_qhc"
TAIL_LIGHT = "/m/0h8m331"
GAUGES = {"/m/02rs44", "/m/0jmbc", "/m/01hyhj", "/m/0fmzb3"}  # velocímetro, odómetro, tacómetro, computadora de viaje
GAUGE = "/m/05kc0j"
STEERING = {"/m/03b6_4", "/m/0fy8r0", "/m/07zm1k"}  # volante, consola central, palanca de cambios
SEATS = {"/m/0268t21", "/m/0dkzw"}  # asiento, cinturón
ENGINE = "/m/02mk9"
ENGINE_PART = "/m/0h8lsgn"
TIRE_DETAIL = {"/m/0h8pb3l", "/m/04tkfx", "/m/02q8tbd", "/m/047vmg8", "/m/01sdr3"}  # llanta, banda, aro, rin, copa
PEOPLE = {"/m/01g317", "/m/0dzct", "/m/04yx4", "/m/03bt1vf", "/m/01bl7v", "/m/05r655", "/m/04hgtk"}

GROUPS = ("exterior", "odometer", "interior_front", "interior_rear", "engine", "tires", "other")
GROUP_SLOT = {
    "odometer": "DASHBOARD_ODOMETER",
    "interior_front": "INTERIOR_FRONT",
    "interior_rear": "INTERIOR_REAR",
    "engine": "ENGINE",
    "tires": "TIRES",
    "other": "OTHER",
}
DEFAULT_CAPS = {
    "exterior": 2500,
    "odometer": 800,
    "interior_front": 800,
    "interior_rear": 600,
    "engine": 800,
    "tires": 800,
    "other": 600,
}

# Umbrales de la selección y de la sugerencia (áreas y posiciones normalizadas a 0..1).
MIN_MAIN_CAR_AREA = 0.20
MAX_SECOND_VEHICLE_RATIO = 0.35
FAR_CAR_AREA = 0.05
MIN_TIRE_AREA = 0.15
PLATE_CENTER_BAND = (0.38, 0.62)
STRAIGHT_MAX_ASPECT = 1.7
SIDE_MIN_ASPECT = 2.0
BLUR_MARGIN = 0.15


class CandidateError(Exception):
    pass


class NotInBucket(CandidateError):
    pass


@dataclass(frozen=True)
class Box:
    label: str
    xmin: float
    xmax: float
    ymin: float
    ymax: float
    group_of: bool = False
    depiction: bool = False
    inside: bool = False

    @property
    def width(self) -> float:
        return max(0.0, self.xmax - self.xmin)

    @property
    def height(self) -> float:
        return max(0.0, self.ymax - self.ymin)

    @property
    def area(self) -> float:
        return self.width * self.height

    @property
    def cx(self) -> float:
        return (self.xmin + self.xmax) / 2

    @property
    def cy(self) -> float:
        return (self.ymin + self.ymax) / 2

    def contains_center_of(self, other: "Box") -> bool:
        return self.xmin <= other.cx <= self.xmax and self.ymin <= other.cy <= self.ymax


@dataclass
class ImageInfo:
    image_id: str
    subset: str
    labels: set[str] = field(default_factory=set)
    boxes: list[Box] = field(default_factory=list)


@dataclass(frozen=True)
class Suggestion:
    slot: str | None
    choices: tuple[str, ...]
    reason: str


# ---------------------------------------------------------------- selección


def main_car(boxes: Iterable[Box]) -> Box | None:
    cars = [box for box in boxes if box.label == CAR and not box.group_of and not box.depiction]
    return max(cars, key=lambda box: box.area, default=None)


def is_single_main_car(info: ImageInfo) -> bool:
    """Un auto ocupa buena parte del cuadro y ningún otro vehículo compite con él."""
    car = main_car(info.boxes)
    if car is None or car.inside or car.area < MIN_MAIN_CAR_AREA:
        return False
    for box in info.boxes:
        if box is car or box.label not in ({CAR} | OTHER_VEHICLES):
            continue
        if box.group_of and box.area >= MAX_SECOND_VEHICLE_RATIO:
            return False
        if box.area >= MAX_SECOND_VEHICLE_RATIO * car.area:
            return False
    return True


def detail_group(labels: set[str], boxes: Sequence[Box] = ()) -> str | None:
    """Grupo de detalle según las etiquetas de imagen, o None."""
    if labels & GAUGES or (GAUGE in labels and (CAR in labels or labels & STEERING)):
        return "odometer"
    if labels & STEERING:
        return "interior_front"
    if labels & SEATS and CAR in labels:
        return "interior_rear"
    if ENGINE_PART in labels or (ENGINE in labels and CAR in labels):
        return "engine"
    if boxes:
        car = main_car(boxes)
        wheels = [box for box in boxes if box.label in (TIRE, WHEEL) and not box.group_of]
        if wheels and max(box.area for box in wheels) >= MIN_TIRE_AREA and (car is None or car.area < 0.5):
            return "tires"
    elif labels & TIRE_DETAIL:
        return "tires"
    return None


def classify_for_selection(info: ImageInfo, has_boxes: bool) -> str | None:
    labels = info.labels
    if not has_boxes and labels & (PEOPLE | {PLATE}):
        return None  # sin cajas no se pueden difuminar
    group = detail_group(labels, info.boxes if has_boxes else ())
    if group:
        return group
    if not has_boxes:
        return None
    if is_single_main_car(info):
        return "exterior"
    if not labels & VEHICLE_ANY and not any(box.label in VEHICLE_ANY for box in info.boxes):
        return "other"
    car = main_car(info.boxes)
    if car is not None and car.area < FAR_CAR_AREA:
        return "other"
    return None


def select(infos: Iterable[ImageInfo], boxed_subsets: set[str], caps: dict[str, int], seed: int) -> dict[str, list[ImageInfo]]:
    """Agrupa las fotos y toma una muestra reproducible por grupo."""
    grouped: dict[str, list[ImageInfo]] = defaultdict(list)
    for info in infos:
        group = classify_for_selection(info, info.subset in boxed_subsets)
        if group:
            grouped[group].append(info)
    rng = random.Random(seed)
    chosen: dict[str, list[ImageInfo]] = {}
    for group in GROUPS:
        items = sorted(grouped.get(group, []), key=lambda info: info.image_id)
        rng.shuffle(items)
        chosen[group] = items[: caps.get(group, 0)]
    return chosen


# ---------------------------------------------------------------- sugerencia


def suggest(group: str, labels: set[str], boxes: Sequence[Box], width: int, height: int) -> Suggestion:
    """Toma sugerida para una foto ya descargada (las cajas son relativas a la foto rotada)."""
    if group != "exterior":
        slot = GROUP_SLOT[group]
        return Suggestion(slot, (slot,), f"etiquetas de Open Images del grupo {group}")
    car = main_car(boxes)
    if car is None or width <= 0 or height <= 0:
        return Suggestion(None, ("FRONT", "REAR", "LEFT", "RIGHT"), "sin caja del auto")
    aspect = (car.width * width) / max(1e-6, car.height * height)
    front = bool(labels & {HEADLAMP, GRILLE})
    rear = TAIL_LIGHT in labels
    end = "FRONT" if front and not rear else "REAR" if rear and not front else None
    plates = [box for box in boxes if box.label == PLATE and car.contains_center_of(box)]
    if plates:
        plate = max(plates, key=lambda box: box.area)
        relative = (plate.cx - car.xmin) / max(1e-6, car.width)
        low, high = PLATE_CENTER_BAND
        if low <= relative <= high and aspect < STRAIGHT_MAX_ASPECT:
            if end:
                return Suggestion(end, (end,), "placa centrada y luces del mismo extremo")
            return Suggestion(None, ("FRONT", "REAR"), "placa centrada: frente o trasera")
        # Placa a la izquierda del auto en la foto: se ve el frente con el costado izquierdo,
        # o la trasera con el costado derecho (izquierda y derecha del vehículo).
        if relative < low:
            pair = ("FRONT_LEFT", "REAR_RIGHT")
        elif relative > high:
            pair = ("FRONT_RIGHT", "REAR_LEFT")
        else:
            return Suggestion(None, ("FRONT_LEFT", "FRONT_RIGHT", "REAR_LEFT", "REAR_RIGHT"), "placa centrada en un auto alargado")
        if end == "FRONT":
            return Suggestion(pair[0], pair[:1], "placa a un lado y luces delanteras")
        if end == "REAR":
            return Suggestion(pair[1], pair[1:], "placa a un lado y luces traseras")
        return Suggestion(None, pair, "placa a un lado: esquina")
    wheels = [box for box in boxes if box.label in (WHEEL, TIRE) and car.contains_center_of(box)]
    if aspect >= SIDE_MIN_ASPECT and len(wheels) >= 2:
        positions = [(box.cx - car.xmin) / max(1e-6, car.width) for box in wheels]
        if min(positions) < 0.35 and max(positions) > 0.65:
            return Suggestion(None, ("LEFT", "RIGHT"), "auto alargado con ruedas en los dos extremos: costado")
    return Suggestion(None, ("FRONT_LEFT", "FRONT_RIGHT", "REAR_LEFT", "REAR_RIGHT", "LEFT", "RIGHT", "FRONT", "REAR"), "exterior sin pistas suficientes")


# ---------------------------------------------------------------- imágenes


def rotate(image: Image.Image, degrees: float | None) -> Image.Image:
    """Aplica la rotación de los metadatos de Open Images (grados en sentido horario)."""
    if not degrees or math.isnan(degrees):  # algunas filas traen «nan»
        return image
    turns = int(round(degrees / 90)) % 4
    if turns == 0:
        return image
    return image.rotate(-90 * turns, expand=True)


def blur_regions(image: Image.Image, boxes: Iterable[Box], margin: float = BLUR_MARGIN) -> int:
    """Pixela y difumina las cajas con un margen. Devuelve cuántas regiones tapó."""
    width, height = image.size
    count = 0
    for box in boxes:
        dx, dy = box.width * margin, box.height * margin
        left = max(0, int((box.xmin - dx) * width))
        top = max(0, int((box.ymin - dy) * height))
        right = min(width, int((box.xmax + dx) * width) + 1)
        bottom = min(height, int((box.ymax + dy) * height) + 1)
        if right - left < 2 or bottom - top < 2:
            continue
        region = image.crop((left, top, right, bottom))
        small = region.resize((max(1, region.width // 12), max(1, region.height // 12)), Image.BILINEAR)
        covered = small.resize(region.size, Image.NEAREST).filter(ImageFilter.GaussianBlur(radius=max(2, region.width // 20)))
        image.paste(covered, (left, top))
        count += 1
    return count


def normalize(data: bytes, rotation: float | None, private_boxes: Sequence[Box], max_side: int, quality: int) -> tuple[bytes, int, int, int]:
    """Rota, difumina, reduce y recodifica sin metadatos. Devuelve bytes, ancho, alto y regiones tapadas."""
    with Image.open(io.BytesIO(data)) as opened:
        rgb = opened.convert("RGB")
    rgb = rotate(rgb, rotation)
    width, height = rgb.size
    covered = blur_regions(rgb, private_boxes)
    rgb.thumbnail((max_side, max_side))
    out = io.BytesIO()
    rgb.save(out, format="JPEG", quality=quality)
    return out.getvalue(), width, height, covered


# ---------------------------------------------------------------- lectura de metadatos


def read_csv(path: Path) -> Iterable[dict[str, str]]:
    with path.open(newline="", encoding="utf-8") as handle:
        yield from csv.DictReader(handle)


def flag(value: str) -> bool:
    return value.strip() == "1"


def is_positive(confidence: str) -> bool:
    """Open Images escribe los positivos como «1» o «1.0» según la fuente de la verificación."""
    try:
        return float(confidence) >= 0.5
    except ValueError:
        return False


def load_infos(meta_dir: Path, include_train: bool) -> dict[str, ImageInfo]:
    infos: dict[str, ImageInfo] = {}
    for subset, labels_file, boxes_file in (
        ("validation", "oidv7-val-annotations-human-imagelabels.csv", "validation-annotations-bbox.csv"),
        ("test", "oidv7-test-annotations-human-imagelabels.csv", "test-annotations-bbox.csv"),
    ):
        for row in read_csv(meta_dir / labels_file):
            if is_positive(row["Confidence"]):
                infos.setdefault(row["ImageID"], ImageInfo(row["ImageID"], subset)).labels.add(row["LabelName"])
        for row in read_csv(meta_dir / boxes_file):
            if row["LabelName"] not in BOX_LABELS:
                continue
            info = infos.setdefault(row["ImageID"], ImageInfo(row["ImageID"], subset))
            info.boxes.append(
                Box(
                    row["LabelName"],
                    float(row["XMin"]),
                    float(row["XMax"]),
                    float(row["YMin"]),
                    float(row["YMax"]),
                    group_of=flag(row["IsGroupOf"]),
                    depiction=flag(row["IsDepiction"]),
                    inside=flag(row["IsInside"]),
                )
            )
    train = meta_dir / "train-pos.csv"
    hosted_file = meta_dir / "train-boxable-ids.txt"
    # El bucket público solo guarda las fotos de entrenamiento con cajas: si está la lista, se filtra.
    hosted = set(hosted_file.read_text(encoding="utf-8").split()) if hosted_file.exists() else None
    if include_train and train.exists():
        with train.open(newline="", encoding="utf-8") as handle:
            for image_id, label in csv.reader(handle):
                if hosted is not None and image_id not in hosted:
                    continue
                if image_id not in infos:
                    infos[image_id] = ImageInfo(image_id, "train")
                if infos[image_id].subset == "train":
                    infos[image_id].labels.add(label)
    return infos


def load_metadata(meta_dir: Path) -> dict[str, dict[str, str]]:
    meta: dict[str, dict[str, str]] = {}
    for name in ("validation-images-with-rotation.csv", "test-images-with-rotation.csv", "train-meta.csv"):
        path = meta_dir / name
        if path.exists():
            for row in read_csv(path):
                meta[row["ImageID"]] = row
    return meta


# ---------------------------------------------------------------- comandos


def command_select(args: argparse.Namespace) -> int:
    infos = load_infos(args.meta_dir, include_train=not args.no_train)
    caps = dict(DEFAULT_CAPS)
    for item in args.cap or []:
        group, _, value = item.partition("=")
        if group not in caps or not value.isdigit():
            raise CandidateError(f"--cap must be group=number with a group in {', '.join(GROUPS)}")
        caps[group] = int(value)
    chosen = select(infos.values(), {"validation", "test"}, caps, args.seed)
    args.out_dir.mkdir(parents=True, exist_ok=True)
    with (args.out_dir / "selection.csv").open("w", newline="", encoding="utf-8") as handle:
        writer = csv.writer(handle)
        writer.writerow(["image_id", "subset", "group"])
        for group in GROUPS:
            for info in chosen[group]:
                writer.writerow([info.image_id, info.subset, group])
    train_ids = sorted(info.image_id for group in GROUPS for info in chosen[group] if info.subset == "train")
    (args.out_dir / "train-ids.txt").write_text("".join(f"{image_id}\n" for image_id in train_ids), encoding="utf-8")
    counts = {group: len(chosen[group]) for group in GROUPS}
    print(json.dumps({"selected": counts, "trainIds": len(train_ids)}, indent=2))
    return 0


def fetch_one(url: str, timeout: float, retries: int = 3) -> bytes:
    last: Exception | None = None
    for attempt in range(retries):
        try:
            request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
            with urllib.request.urlopen(request, timeout=timeout) as response:
                return response.read()
        except urllib.error.HTTPError as error:
            if error.code in (403, 404):
                # El bucket público solo guarda las fotos de entrenamiento que tienen cajas.
                raise NotInBucket(f"HTTP {error.code}") from None
            last = error
            time.sleep(1 + attempt)
        except Exception as error:  # noqa: BLE001 - se reintenta cualquier falla de red
            last = error
            time.sleep(1 + attempt)
    raise CandidateError(f"download failed: {type(last).__name__}")


def credit_line(meta: dict[str, str]) -> str:
    title = meta.get("Title") or "Sin título"
    author = meta.get("Author") or "autor desconocido"
    return f"«{title}» por {author}, CC BY 2.0"


def command_fetch(args: argparse.Namespace) -> int:
    selection = list(read_csv(args.out_dir / "selection.csv"))
    infos = load_infos(args.meta_dir, include_train=True)
    meta = load_metadata(args.meta_dir)
    images_dir = args.out_dir / "images"
    images_dir.mkdir(parents=True, exist_ok=True)

    work = []
    skipped = Counter()
    for row in selection:
        image_id, group = row["image_id"], row["group"]
        info = meta.get(image_id)
        if info is None:
            skipped["sin metadatos (correr el filtro de train-meta.csv)"] += 1
            continue
        if info.get("License", "").strip() != CC_BY_2:
            skipped["licencia distinta de CC BY 2.0"] += 1
            continue
        work.append((image_id, row["subset"], group, info))

    def process(item):
        image_id, subset, group, info = item
        target = images_dir / f"{image_id}.jpg"
        record = infos.get(image_id) or ImageInfo(image_id, subset)
        private = [box for box in record.boxes if box.label in (PLATE, FACE)]
        rotation = float(info["Rotation"]) if info.get("Rotation", "").strip() else None
        if target.exists() and (args.out_dir / "dims" / f"{image_id}.json").exists():
            dims = json.loads((args.out_dir / "dims" / f"{image_id}.json").read_text())
        else:
            data = fetch_one(IMAGE_URL.format(subset=subset, image_id=image_id), args.timeout)
            payload, width, height, covered = normalize(data, rotation, private, args.max_side, args.quality)
            target.write_bytes(payload)
            dims = {"width": width, "height": height, "covered": covered}
            (args.out_dir / "dims").mkdir(exist_ok=True)
            (args.out_dir / "dims" / f"{image_id}.json").write_text(json.dumps(dims))
        suggestion = suggest(group, record.labels, record.boxes, dims["width"], dims["height"])
        return image_id, subset, group, info, dims, suggestion

    results = []
    with ThreadPoolExecutor(max_workers=args.workers) as pool:
        futures = [pool.submit(process, item) for item in work]
        for done, future in enumerate(as_completed(futures), 1):
            try:
                results.append(future.result())
            except NotInBucket:
                skipped["no está en el bucket público de Open Images"] += 1
            except Exception as error:  # noqa: BLE001
                skipped[f"falla: {type(error).__name__}: {str(error)[:60]}"] += 1
            if done % 250 == 0:
                print(f"{done}/{len(futures)}", file=sys.stderr, flush=True)
    results.sort(key=lambda item: (GROUPS.index(item[2]), item[0]))

    with (args.out_dir / "candidates.csv").open("w", newline="", encoding="utf-8") as handle:
        writer = csv.writer(handle)
        writer.writerow(["path", "image_id", "subset", "group", "suggested", "choices", "reason", "blurred_regions"])
        for image_id, subset, group, _info, dims, suggestion in results:
            writer.writerow([f"images/{image_id}.jpg", image_id, subset, group, suggestion.slot or "", "|".join(suggestion.choices), suggestion.reason, dims["covered"]])
    write_attribution(args.out_dir, results)
    write_review(args.out_dir, results)
    summary = {
        "images": len(results),
        "byGroup": dict(Counter(item[2] for item in results)),
        "withExactSuggestion": sum(1 for item in results if item[5].slot),
        "skipped": dict(skipped),
        "license": "Fotos CC BY 2.0 (Flickr, vía Open Images V7); anotaciones CC BY 4.0 (Google).",
    }
    write_json(args.out_dir / "summary.json", summary)
    print(json.dumps(summary, indent=2, ensure_ascii=False))
    return 0


def write_attribution(out_dir: Path, results) -> None:
    with (out_dir / "ATTRIBUTION.csv").open("w", newline="", encoding="utf-8") as handle:
        writer = csv.writer(handle)
        writer.writerow(["file", "image_id", "title", "author", "author_profile", "source_page", "license", "changes"])
        for image_id, _subset, _group, info, _dims, _suggestion in results:
            writer.writerow([
                f"images/{image_id}.jpg",
                image_id,
                info.get("Title", ""),
                info.get("Author", ""),
                info.get("AuthorProfileURL", ""),
                info.get("OriginalLandingURL", ""),
                info.get("License", ""),
                "rotada según Open Images, placas y rostros difuminados, lado mayor reducido a 1024 px, sin metadatos",
            ])
    (out_dir / "ATTRIBUTION.md").write_text(
        "# Atribución\n\n"
        "Fotos de Flickr publicadas con licencia [CC BY 2.0](https://creativecommons.org/licenses/by/2.0/), "
        "obtenidas por medio de [Open Images V7](https://storage.googleapis.com/openimages/web/index.html). "
        "Las anotaciones de Open Images son de Google, con licencia "
        "[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).\n\n"
        "Cada foto fue modificada: rotada según los metadatos, con placas y rostros difuminados, reducida a "
        "1024 px por el lado mayor y recodificada sin metadatos. Autor, título y página de origen de cada una "
        "están en `ATTRIBUTION.csv`.\n\n"
        "Open Images no garantiza la licencia de cada foto: quien la publicó en Flickr declaró la licencia. "
        "Si un autor lo pide, la foto sale del dataset siguiente.\n",
        encoding="utf-8",
    )


REVIEW_TEMPLATE = """<!doctype html>
<html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Revisión de candidatos · Motoria</title>
<style>
:root{color-scheme:light dark;--b:#d0d4dc;--a:#0b5fff;--ok:#127a3a;--bg:#fff;--fg:#141821;--mu:#5b6270}
@media (prefers-color-scheme:dark){:root{--b:#3a4050;--a:#6f9bff;--ok:#4cc27a;--bg:#14171d;--fg:#eef1f6;--mu:#a6adbb}}
body{font:14px/1.4 system-ui,sans-serif;margin:0;background:var(--bg);color:var(--fg)}
header{position:sticky;top:0;background:var(--bg);border-bottom:1px solid var(--b);padding:10px 16px;z-index:2;display:flex;flex-wrap:wrap;gap:8px;align-items:center}
header h1{font-size:16px;margin:0 12px 0 0}
button,select{font:inherit;border:1px solid var(--b);background:transparent;color:inherit;border-radius:6px;padding:4px 8px;cursor:pointer;min-height:32px}
button[aria-pressed=true]{background:var(--a);color:#fff;border-color:var(--a)}
.primary{background:var(--a);color:#fff;border-color:var(--a)}
main{display:grid;grid-template-columns:repeat(auto-fill,minmax(240px,1fr));gap:12px;padding:16px}
figure{margin:0;border:2px solid var(--b);border-radius:8px;overflow:hidden;display:flex;flex-direction:column}
figure.done{border-color:var(--ok)}figure.discarded{opacity:.45}
figure img{width:100%;aspect-ratio:4/3;object-fit:contain;background:#000}
figcaption{padding:8px;display:flex;flex-direction:column;gap:6px}
.why,.credit{color:var(--mu);font-size:12px}.row{display:flex;flex-wrap:wrap;gap:4px}
.stat{color:var(--mu)}
</style></head><body>
<header>
<h1>Candidatos de Open Images</h1>
<label>Grupo <select id="group"></select></label>
<label><input type="checkbox" id="pending"> Solo pendientes</label>
<button id="acceptAll" title="Confirma la sugerencia exacta de cada foto visible que aún no tiene etiqueta">Aceptar sugeridas visibles</button>
<button id="export" class="primary">Exportar labels.csv</button>
<span class="stat" id="stat" aria-live="polite"></span>
</header>
<main id="grid"></main>
<script>
const DATA = __DATA__;
const LABELS = __LABELS__;
const NAMES = {FRONT:"Frente",REAR:"Trasera",LEFT:"Costado izquierdo",RIGHT:"Costado derecho",FRONT_LEFT:"3/4 delantero izquierdo",FRONT_RIGHT:"3/4 delantero derecho",REAR_LEFT:"3/4 trasero izquierdo",REAR_RIGHT:"3/4 trasero derecho",INTERIOR_FRONT:"Interior delantero",INTERIOR_REAR:"Interior trasero",DASHBOARD_ODOMETER:"Tablero y odómetro",ENGINE:"Motor",TIRES:"Llantas",VIN:"VIN",OTHER:"Otra (OTHER)"};
const KEY = "motoria-oi-review:" + DATA.length;
const state = JSON.parse(localStorage.getItem(KEY) || "{}");
const save = () => localStorage.setItem(KEY, JSON.stringify(state));
const groupSel = document.getElementById("group"), grid = document.getElementById("grid");
["todos", ...new Set(DATA.map(d => d.group))].forEach(g => groupSel.add(new Option(g, g)));
function stat(){const done=Object.values(state).filter(v=>v&&v!=="DISCARD").length,disc=Object.values(state).filter(v=>v==="DISCARD").length;document.getElementById("stat").textContent=`${done} etiquetadas · ${disc} descartadas · ${DATA.length-done-disc} pendientes`;}
function card(d){
  const f=document.createElement("figure");f.dataset.id=d.id;
  const img=document.createElement("img");img.loading="lazy";img.src=d.path;img.alt=`Foto ${d.id}`;f.append(img);
  const c=document.createElement("figcaption");
  const row=document.createElement("div");row.className="row";
  const pick=v=>{state[d.id]=v;save();paint();stat();};
  for(const s of d.choices){const b=document.createElement("button");b.textContent=NAMES[s]||s;b.dataset.v=s;b.onclick=()=>pick(s);row.append(b);}
  const sel=document.createElement("select");sel.setAttribute("aria-label","Otra toma");sel.add(new Option("Otra toma…",""));
  LABELS.forEach(s=>sel.add(new Option(NAMES[s]||s,s)));sel.onchange=()=>{if(sel.value)pick(sel.value);};
  const x=document.createElement("button");x.textContent="Descartar";x.dataset.v="DISCARD";x.onclick=()=>pick("DISCARD");
  row.append(sel,x);
  const why=document.createElement("div");why.className="why";why.textContent=(d.suggested?"Sugerida: "+(NAMES[d.suggested]||d.suggested)+" · ":"")+d.reason;
  const cr=document.createElement("div");cr.className="credit";const a=document.createElement("a");a.href=d.page;a.target="_blank";a.rel="noopener noreferrer";a.textContent=d.credit;cr.append(a);
  c.append(row,why,cr);f.append(c);
  function paint(){const v=state[d.id];f.classList.toggle("done",!!v&&v!=="DISCARD");f.classList.toggle("discarded",v==="DISCARD");
    row.querySelectorAll("button").forEach(b=>b.setAttribute("aria-pressed",String(b.dataset.v===v)));sel.value=v&&v!=="DISCARD"&&!d.choices.includes(v)?v:"";}
  paint();f.paint=paint;return f;
}
function render(){grid.replaceChildren();const g=groupSel.value,p=document.getElementById("pending").checked;
  DATA.filter(d=>(g==="todos"||d.group===g)&&(!p||!state[d.id])).forEach(d=>grid.append(card(d)));stat();}
groupSel.onchange=render;document.getElementById("pending").onchange=render;
document.getElementById("acceptAll").onclick=()=>{const ids=new Set([...grid.children].map(f=>f.dataset.id));
  DATA.forEach(d=>{if(ids.has(d.id)&&d.suggested&&!state[d.id])state[d.id]=d.suggested;});save();[...grid.children].forEach(f=>f.paint());stat();};
document.getElementById("export").onclick=()=>{const rows=["path,slot,vehicle_id,split,source"];
  DATA.forEach(d=>{const v=state[d.id];if(v&&v!=="DISCARD")rows.push(`${d.path},${v},oi-${d.id},,openimages`);});
  const a=document.createElement("a");a.href=URL.createObjectURL(new Blob([rows.join("\\n")+"\\n"],{type:"text/csv"}));a.download="labels.csv";a.click();};
render();
</script></body></html>
"""


def write_review(out_dir: Path, results) -> None:
    data = [
        {
            "id": image_id,
            "path": f"images/{image_id}.jpg",
            "group": group,
            "suggested": suggestion.slot,
            "choices": list(suggestion.choices),
            "reason": suggestion.reason,
            "credit": credit_line(info),
            "page": info.get("OriginalLandingURL", ""),
        }
        for image_id, _subset, group, info, _dims, suggestion in results
    ]
    # El JSON va dentro de <script>: se escapan los caracteres que podrían cerrarlo.
    payload = json.dumps(data, ensure_ascii=False).replace("<", "\\u003c").replace(">", "\\u003e").replace("&", "\\u0026")
    page = REVIEW_TEMPLATE.replace("__DATA__", payload).replace("__LABELS__", json.dumps(list(KNOWN_LABELS)))
    (out_dir / "review.html").write_text(page, encoding="utf-8")


def parse_args(argv: Sequence[str] | None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__.split("\n", 1)[0])
    sub = parser.add_subparsers(dest="command", required=True)
    sel = sub.add_parser("select", help="elige los candidatos a partir de los metadatos")
    sel.add_argument("--meta-dir", type=Path, required=True)
    sel.add_argument("--out-dir", type=Path, required=True)
    sel.add_argument("--seed", type=int, default=DEFAULT_SEED)
    sel.add_argument("--cap", action="append", help="tope por grupo, por ejemplo exterior=3000")
    sel.add_argument("--no-train", action="store_true", help="no usar train-pos.csv")
    fet = sub.add_parser("fetch", help="descarga, difumina, normaliza, sugiere y arma review.html")
    fet.add_argument("--meta-dir", type=Path, required=True)
    fet.add_argument("--out-dir", type=Path, required=True)
    fet.add_argument("--workers", type=int, default=16)
    fet.add_argument("--timeout", type=float, default=30.0)
    fet.add_argument("--max-side", type=int, default=1024)
    fet.add_argument("--quality", type=int, default=90)
    return parser.parse_args(argv)


def main(argv: Sequence[str] | None = None) -> int:
    args = parse_args(argv)
    try:
        return command_select(args) if args.command == "select" else command_fetch(args)
    except (CandidateError, OSError, KeyError) as error:
        print(f"error: {error}", file=sys.stderr)
        return 2


if __name__ == "__main__":
    sys.exit(main())
