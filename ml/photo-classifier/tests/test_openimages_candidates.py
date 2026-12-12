"""Reglas de selección, sugerencia y privacidad de los candidatos de Open Images (sin red)."""

from __future__ import annotations

import io
import json

from PIL import Image

from training.openimages_candidates import (
    CAR,
    FACE,
    GAUGES,
    HEADLAMP,
    PLATE,
    TAIL_LIGHT,
    TIRE,
    WHEEL,
    Box,
    ImageInfo,
    blur_regions,
    classify_for_selection,
    is_positive,
    normalize,
    rotate,
    select,
    suggest,
    write_review,
)

PERSON = "/m/01g317"


def car(xmin=0.1, xmax=0.9, ymin=0.2, ymax=0.8, **flags) -> Box:
    return Box(CAR, xmin, xmax, ymin, ymax, **flags)


def plate_at(cx: float, cy: float = 0.7) -> Box:
    return Box(PLATE, cx - 0.05, cx + 0.05, cy - 0.02, cy + 0.02)


def test_single_dominant_car_is_an_exterior_candidate():
    info = ImageInfo("a", "validation", {CAR}, [car()])
    assert classify_for_selection(info, has_boxes=True) == "exterior"


def test_two_big_cars_or_a_small_car_are_not_exteriors():
    two = ImageInfo("b", "validation", {CAR}, [car(), car(0.5, 0.95, 0.3, 0.9)])
    assert classify_for_selection(two, has_boxes=True) is None
    far = ImageInfo("c", "validation", {CAR}, [car(0.4, 0.5, 0.4, 0.45)])
    assert classify_for_selection(far, has_boxes=True) == "other"


def test_depicted_or_from_inside_cars_are_not_exteriors():
    drawing = ImageInfo("d", "validation", {CAR}, [car(depiction=True)])
    inside = ImageInfo("e", "validation", {CAR}, [car(inside=True)])
    assert classify_for_selection(drawing, has_boxes=True) != "exterior"
    assert classify_for_selection(inside, has_boxes=True) != "exterior"


def test_detail_groups_come_from_image_labels():
    gauge = next(iter(GAUGES))
    assert classify_for_selection(ImageInfo("f", "train", {gauge}), has_boxes=False) == "odometer"
    assert classify_for_selection(ImageInfo("g", "train", {"/m/03b6_4"}), has_boxes=False) == "interior_front"
    assert classify_for_selection(ImageInfo("h", "train", {"/m/02mk9"}), has_boxes=False) is None  # motor sin auto
    assert classify_for_selection(ImageInfo("i", "train", {"/m/02mk9", CAR}), has_boxes=False) == "engine"


def test_without_boxes_people_and_plates_are_excluded():
    gauge = next(iter(GAUGES))
    assert classify_for_selection(ImageInfo("j", "train", {gauge, PERSON}), has_boxes=False) is None
    assert classify_for_selection(ImageInfo("k", "train", {gauge, PLATE}), has_boxes=False) is None


def test_big_wheel_box_is_a_tire_candidate():
    info = ImageInfo("l", "validation", {TIRE}, [Box(TIRE, 0.1, 0.7, 0.1, 0.8)])
    assert classify_for_selection(info, has_boxes=True) == "tires"


def test_selection_is_reproducible_and_capped():
    infos = [ImageInfo(f"id{n}", "validation", {CAR}, [car()]) for n in range(50)]
    first = select(infos, {"validation"}, {"exterior": 10}, seed=7)
    second = select(list(reversed(infos)), {"validation"}, {"exterior": 10}, seed=7)
    assert [i.image_id for i in first["exterior"]] == [i.image_id for i in second["exterior"]]
    assert len(first["exterior"]) == 10


def test_centered_plate_is_front_or_rear_and_lights_decide():
    boxes = [car(0.2, 0.8, 0.2, 0.8), plate_at(0.5)]
    assert suggest("exterior", {CAR}, boxes, 1000, 1000).choices == ("FRONT", "REAR")
    assert suggest("exterior", {CAR, HEADLAMP}, boxes, 1000, 1000).slot == "FRONT"
    assert suggest("exterior", {CAR, TAIL_LIGHT}, boxes, 1000, 1000).slot == "REAR"


def test_plate_on_the_left_is_front_left_or_rear_right():
    # Visto desde la esquina delantera izquierda, el frente queda a la izquierda de la foto.
    boxes = [car(), plate_at(0.2)]
    assert suggest("exterior", {CAR}, boxes, 1000, 800).choices == ("FRONT_LEFT", "REAR_RIGHT")
    assert suggest("exterior", {CAR, HEADLAMP}, boxes, 1000, 800).slot == "FRONT_LEFT"
    assert suggest("exterior", {CAR, TAIL_LIGHT}, boxes, 1000, 800).slot == "REAR_RIGHT"


def test_plate_on_the_right_is_front_right_or_rear_left():
    boxes = [car(), plate_at(0.8)]
    assert suggest("exterior", {CAR}, boxes, 1000, 800).choices == ("FRONT_RIGHT", "REAR_LEFT")


def test_long_car_with_wheels_at_both_ends_is_a_side():
    boxes = [car(0.05, 0.95, 0.4, 0.7), Box(WHEEL, 0.1, 0.25, 0.55, 0.7), Box(WHEEL, 0.75, 0.9, 0.55, 0.7)]
    suggestion = suggest("exterior", {CAR}, boxes, 1600, 900)
    assert suggestion.slot is None and suggestion.choices == ("LEFT", "RIGHT")


def test_detail_groups_suggest_their_slot():
    assert suggest("odometer", set(), [], 10, 10).slot == "DASHBOARD_ODOMETER"
    assert suggest("other", set(), [], 10, 10).slot == "OTHER"


def test_rotation_follows_open_images_degrees():
    image = Image.new("RGB", (40, 20))
    assert rotate(image, 90).size == (20, 40)
    assert rotate(image, None).size == (40, 20)
    assert rotate(image, 180).size == (40, 20)
    assert rotate(image, float("nan")).size == (40, 20)


def test_blur_covers_the_private_region_and_nothing_else():
    image = Image.new("RGB", (200, 100), "white")
    for x in range(80, 120, 2):
        for y in range(40, 60):
            image.putpixel((x, y), (0, 0, 0))
    before_corner = image.getpixel((5, 5))
    covered = blur_regions(image, [Box(PLATE, 0.4, 0.6, 0.4, 0.6)])
    assert covered == 1
    assert image.getpixel((5, 5)) == before_corner
    stripes = {image.getpixel((x, 50)) for x in range(84, 116)}
    assert len(stripes) > 2 or all(abs(p[0] - 128) < 100 for p in stripes)  # las rayas ya no se distinguen


def test_normalize_strips_metadata_and_limits_the_side():
    source = Image.new("RGB", (3000, 1500), "gray")
    buffer = io.BytesIO()
    source.save(buffer, format="JPEG", exif=b"Exif\x00\x00MM\x00*\x00\x00\x00\x08\x00\x00")
    payload, width, height, covered = normalize(buffer.getvalue(), None, [Box(FACE, 0.1, 0.2, 0.1, 0.2)], 1024, 90)
    assert (width, height, covered) == (3000, 1500, 1)
    with Image.open(io.BytesIO(payload)) as out:
        assert max(out.size) == 1024
        assert not out.info.get("exif")


def test_review_page_escapes_titles(tmp_path):
    from training.openimages_candidates import Suggestion

    info = {"Title": "</script><b>x", "Author": "a", "OriginalLandingURL": "https://www.flickr.com/x"}
    write_review(tmp_path, [("id1", "validation", "other", info, {"covered": 0}, Suggestion("OTHER", ("OTHER",), "r"))])
    page = (tmp_path / "review.html").read_text(encoding="utf-8")
    assert "</script><b>" not in page
    start = page.index("const DATA = ") + len("const DATA = ")
    data = json.loads(page[start : page.index(";\n", start)])
    assert data[0]["credit"].startswith("«</script>")


def test_positive_labels_accept_both_spellings():
    assert is_positive("1") and is_positive("1.0")
    assert not is_positive("0.0") and not is_positive("") and not is_positive("x")
