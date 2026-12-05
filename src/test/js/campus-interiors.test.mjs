import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { createFloorPlan, floorCounts } from "../../main/resources/static/js/campus-interiors.js";

test("Every academic room has one placement on its real floor in its own campus", () => {
  const data = JSON.parse(
    readFileSync(new URL("../../main/resources/data/myhug-campus.json", import.meta.url), "utf8"),
  );
  const placements = [];
  for (const campus of ["cs1", "cs2"])
    for (const [code, count] of Object.entries(floorCounts))
      for (let floor = 0; floor < count; floor++) {
        const rooms = data.rooms.filter((r) => r.placeId === `${campus}-${code}`);
        const plan = createFloorPlan(code, floor, rooms);
        assert.equal(new Set(plan.items.map((i) => i.id)).size, plan.items.length);
        for (const item of plan.items) {
          assert.ok(item.name && item.description);
          assert.ok(
            item.x >= 0 && item.x + item.w <= 1200 && item.y >= 0 && item.y + item.h <= 850,
          );
          if (item.academic) {
            assert.equal(rooms.find((r) => r.code === item.id).floor, floor);
            placements.push(`${campus}:${item.id}`);
          }
          if (item.door) {
            const [x, y] = item.door;
            assert.ok(x >= item.x && x <= item.x + item.w);
            assert.ok(y === item.y || y === item.y + item.h || item.w < 60);
          }
        }
        if (!plan.outdoors) {
          assert.ok(plan.items.some((i) => i.type === "wc"));
          const spaces = plan.items.filter((i) => i.w > 60);
          for (let i = 0; i < spaces.length; i++)
            for (let j = i + 1; j < spaces.length; j++) {
              const a = spaces[i],
                b = spaces[j];
              assert.ok(
                a.x + a.w <= b.x || b.x + b.w <= a.x || a.y + a.h <= b.y || b.y + b.h <= a.y,
                `${code} ${floor}: ${a.id} overlaps ${b.id}`,
              );
            }
        }
      }
  assert.equal(placements.length, data.rooms.length);
  assert.equal(new Set(placements).size, data.rooms.length);
});
test("Unknown buildings, fractional floors and missing floors are rejected", () => {
  for (const [code, floor] of [
    ["OTHER", 0],
    ["A", 99],
    ["A", -1],
    ["A", 1.5],
  ])
    assert.throws(() => createFloorPlan(code, floor));
});
test("Only ground floors have external entrances and exits; single-storey facilities have no vertical core", () => {
  for (const [code, count] of Object.entries(floorCounts))
    for (let floor = 0; floor < count; floor++) {
      const plan = createFloorPlan(code, floor);
      if (plan.outdoors) continue;
      assert.equal(Boolean(plan.entrance), floor === 0, `${code} floor ${floor}: entrance`);
      assert.equal(plan.items.filter((i) => i.exterior).length, floor === 0 ? 2 : 0);
      const vertical = plan.items.filter((i) => i.type === "stairs" || i.type === "lift");
      assert.equal(vertical.length, count > 1 ? 3 : 0, `${code} floor ${floor}: vertical core`);
      for (const item of vertical) {
        assert.ok(item.links.length > 0);
        for (const next of item.links) {
          assert.ok(next >= 0 && next < count && next !== floor);
          if (item.type === "stairs") assert.equal(Math.abs(next - floor), 1);
        }
      }
    }
});
test("Lift and stairs remain aligned between floors of a building", () => {
  for (const [code, count] of Object.entries(floorCounts))
    if (count > 1) {
      const ground = createFloorPlan(code, 0);
      for (let floor = 1; floor < count; floor++)
        for (const item of createFloorPlan(code, floor).items.filter((i) => i.links)) {
          const origin = ground.items.find((i) => i.id === item.id);
          assert.deepEqual(
            [item.x, item.y, item.w, item.h, item.door],
            [origin.x, origin.y, origin.w, origin.h, origin.door],
          );
        }
    }
});
test("Assistant navigation catalog matches every displayed floor and facility", () => {
  const corpus = JSON.parse(
    readFileSync(new URL("../../main/resources/data/myhug-campus.json", import.meta.url), "utf8"),
  );
  const catalog = JSON.parse(
    readFileSync(
      new URL("../../main/resources/data/myhug-wayfinding.json", import.meta.url),
      "utf8",
    ),
  );
  for (const [code, count] of Object.entries(floorCounts)) {
    assert.equal(catalog.buildings[code].floors, count);
    for (let floor = 0; floor < count; floor++)
      assert.deepEqual(
        catalog.buildings[code].plans[floor],
        createFloorPlan(
          code,
          floor,
          corpus.rooms.filter((r) => r.placeId === `cs1-${code}`),
        ),
      );
  }
});
