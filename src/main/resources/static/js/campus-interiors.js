// Fictional architectural layouts. Teaching-room codes, floors and equipment are supplied by SQL Server.
const ns = "http://www.w3.org/2000/svg";
export const floorCounts = {
  A: 3,
  B: 4,
  C: 3,
  D: 5,
  LIB: 2,
  HUB: 1,
  CAFE: 1,
  GATE: 1,
  PARK: 1,
  SPORT: 1,
};
const names = {
  A: ["Hỗ trợ CNTT", "Xưởng thiết bị", "Phòng giảng viên", "Không gian lập trình mở"],
  B: ["Studio nhiếp ảnh", "Xưởng thiết kế", "Phòng giảng viên", "Khu làm việc nhóm"],
  C: ["Phòng thực hành kế toán", "Không gian nghiệp vụ", "Phòng giảng viên", "Khu thảo luận"],
  D: ["Phòng luyện ngoại ngữ", "Không gian logistics", "Phòng giảng viên", "Khu tự học"],
};
const area = (id, name, type, x, y, w, h, description, extra = {}) => ({
  id,
  name,
  type,
  x,
  y,
  w,
  h,
  description,
  ...extra,
});
export function createFloorPlan(code, floor, rooms = []) {
  if (
    !Object.hasOwn(floorCounts, code) ||
    !Number.isInteger(floor) ||
    floor < 0 ||
    floor >= floorCounts[code]
  )
    throw new Error("Không có tầng này.");
  const outdoors = ["SPORT", "PARK"].includes(code);
  const items = [];
  if (outdoors) {
    if (code === "PARK")
      items.push(
        area(
          "motorbikes",
          "Khu xe máy",
          "parking",
          100,
          180,
          440,
          200,
          "Các dãy xe máy; lối đi giữa các dãy, di chuyển chậm trong khuôn viên.",
        ),
        area(
          "cars",
          "Khu ô tô",
          "parking",
          660,
          180,
          420,
          200,
          "Vị trí đỗ ô tô, có ô tiếp cận gần lối đi bộ.",
        ),
        area(
          "bikes",
          "Giá xe đạp",
          "parking",
          100,
          460,
          300,
          150,
          "Giá khóa xe đạp và điểm để mũ bảo hiểm.",
        ),
        area(
          "guard",
          "Nhà trực bãi xe",
          "office",
          760,
          460,
          170,
          150,
          "Hỗ trợ vé xe, thất lạc và hướng dẫn di chuyển.",
        ),
        area(
          "pedestrian",
          "Lối ra người đi bộ",
          "exit",
          960,
          460,
          120,
          150,
          "Lối đi tách khỏi luồng xe, nối với đường nội bộ.",
        ),
      );
    else
      items.push(
        area(
          "field",
          "Sân bóng đa năng",
          "field",
          100,
          180,
          580,
          200,
          "Sân tập luyện và hoạt động thể chất; liên hệ đơn vị quản lý trước khi tổ chức sự kiện.",
        ),
        area(
          "court",
          "Sân bóng rổ",
          "field",
          720,
          180,
          360,
          200,
          "Sân bóng rổ ngoài trời, có khu vực ghế nghỉ.",
        ),
        area(
          "changing",
          "Phòng thay đồ",
          "office",
          100,
          460,
          220,
          160,
          "Khu thay đồ và tủ gửi đồ cá nhân.",
        ),
        area(
          "equipment",
          "Kho dụng cụ",
          "office",
          350,
          460,
          220,
          160,
          "Điểm liên hệ mượn và trả dụng cụ thể thao.",
        ),
        area("wc", "Nhà vệ sinh", "wc", 760, 460, 150, 160, "Khu vệ sinh cạnh phòng thay đồ."),
        area("water", "Nước uống", "water", 950, 460, 130, 160, "Điểm tiếp nước uống bên sân."),
      );
    return { code, floor, outdoors, items };
  }
  const vertical = floorCounts[code] > 1;
  const entrance = floor === 0 ? { x: 550, y: 660, w: 100, h: 46 } : null;
  const links = [floor - 1, floor + 1].filter((f) => f >= 0 && f < floorCounts[code]);
  const travel = links.map((f) => (f === 0 ? "tầng trệt" : `tầng ${f}`)).join(" / ");
  items.push(
    area(
      "wc",
      "WC & tiếp cận",
      "wc",
      900,
      180,
      180,
      200,
      "Nhà vệ sinh nam, nữ và buồng tiếp cận.",
      { door: [990, 380] },
    ),
  );
  if (vertical) {
    items.push(
      area(
        "stairs-west",
        "Thang bộ Tây",
        "stairs",
        100,
        180,
        140,
        200,
        `Đi đến ${travel}. Thang nằm trong lõi tòa, không phải cửa ra khuôn viên ở tầng này.`,
        { door: [170, 380], links },
      ),
      area(
        "stairs-east",
        "Thang bộ Đông",
        "stairs",
        900,
        460,
        180,
        180,
        `Đi đến ${travel}. Cửa thang mở ra hành lang của tầng.`,
        { door: [990, 460], links },
      ),
      area(
        "lift",
        "Thang máy",
        "lift",
        100,
        460,
        140,
        180,
        "Sảnh đón thang máy. Chọn tầng đến để di chuyển trong tòa.",
        {
          door: [170, 460],
          links: Array.from({ length: floorCounts[code] }, (_, i) => i).filter((f) => f !== floor),
        },
      ),
    );
  } else {
    const utility =
      code === "CAFE"
        ? ["Kho khô", "Phòng nhân viên", "Kho vệ sinh"]
        : code === "GATE"
          ? ["Kho bảo vệ", "Phòng trực", "Kho thiết bị"]
          : ["Kho vật tư", "Phòng nhân viên", "Phòng kỹ thuật"];
    [
      [100, 180, 140, 200],
      [100, 460, 140, 180],
      [900, 460, 180, 180],
    ].forEach(([x, y, w, h], i) =>
      items.push(
        area(
          `utility-${i}`,
          utility[i],
          "office",
          x,
          y,
          w,
          h,
          "Khu phụ trợ của công trình một tầng; không có thang lên tầng.",
          { door: [x + w / 2, i === 0 ? y + h : y] },
        ),
      ),
    );
  }
  const slots = [
    [260, 180, 300, 200],
    [580, 180, 300, 200],
    [260, 460, 240, 180],
    [700, 460, 180, 180],
  ];
  let functional;
  if (names[code]) {
    const actual = rooms.filter((r) => r.floor === floor);
    functional = actual.map((r) => ({
      id: r.code,
      name: `Phòng ${r.code}`,
      type: "classroom",
      description: r.equipment,
      capacity: r.capacity,
      academic: true,
    }));
    const support = actual.length
      ? names[code].slice(2)
      : floor === 0
        ? ["Tiếp đón & hỗ trợ", names[code][0], "Phòng trực kỹ thuật", "Kho học cụ"]
        : names[code];
    for (let i = 0; functional.length < 4; i++)
      functional.push({
        id: `${code}-${floor}-zone-${i}`,
        name: support[i % support.length],
        type: i === 2 ? "office" : "study",
        description:
          i === 2
            ? "Không gian làm việc của giảng viên và hỗ trợ sinh viên."
            : "Không gian chức năng của tòa; không phải phòng học được xếp lịch.",
      });
  } else {
    const catalog = {
      LIB:
        floor === 0
          ? [
              ["Mượn / trả sách", "counter"],
              ["Kho sách mở", "shelves"],
              ["Tra cứu tài liệu", "study"],
              ["Đọc yên tĩnh", "study"],
            ]
          : [
              ["Không gian tự học", "study"],
              ["Học nhóm", "study"],
              ["Tài liệu số", "classroom"],
              ["Phòng thủ thư", "office"],
            ],
      HUB: [
        ["Tiếp nhận học vụ", "counter"],
        ["Học phí & tài chính", "counter"],
        ["Tư vấn sinh viên", "office"],
        ["Hỗ trợ CNTT", "counter"],
      ],
      CAFE: [
        ["Quầy phục vụ", "counter"],
        ["Bàn ăn sinh viên", "dining"],
        ["Bếp & chuẩn bị", "kitchen"],
        ["Rửa tay / khay", "water"],
      ],
      GATE: [
        ["Bảo vệ & tiếp đón", "office"],
        ["Điểm sơ cứu", "medical"],
        ["Thông tin cơ sở", "counter"],
        ["Đồ thất lạc", "shelves"],
      ],
    };
    functional = catalog[code].map(([name, type], i) => ({
      id: `${code}-${floor}-${i}`,
      name,
      type,
      description: `${name} · ${code === "LIB" ? "Thư viện MyHug" : code === "HUB" ? "Trung tâm hỗ trợ sinh viên" : code === "CAFE" ? "Căng tin MyHug" : "Cổng chính MyHug"}. Liên hệ nhân viên tại khu vực để được hỗ trợ.`,
    }));
  }
  functional.slice(0, 4).forEach((item, i) => {
    const [x, y, w, h] = slots[i];
    items.push({ ...item, x, y, w, h, door: [x + w / 2, i < 2 ? y + h : y] });
  });
  items.push(
    area("water", "Nước uống", "water", 1060, 395, 35, 50, "Điểm tiếp nước tại hành lang.", {
      door: [1075, 420],
    }),
  );
  if (floor === 0)
    items.push(
      area(
        "exit-west",
        "Ra khuôn viên Tây",
        "exit",
        65,
        395,
        40,
        50,
        "Cửa ra ngoài ở tầng trệt, nối với lối đi trong khuôn viên.",
        { door: [85, 420], exterior: true },
      ),
      area(
        "exit-east",
        "Ra khuôn viên Đông",
        "exit",
        1095,
        395,
        40,
        50,
        "Cửa ra ngoài ở tầng trệt, nối với lối đi trong khuôn viên.",
        { door: [1115, 420], exterior: true },
      ),
    );
  return { code, floor, outdoors, vertical, entrance, items };
}

export class CampusInteriors {
  constructor({ svg, places, reset, selectPlace, suppressed, focusArea }) {
    this.svg = svg;
    this.places = places;
    this.reset = reset;
    this.selectPlace = selectPlace;
    this.suppressed = suppressed;
    this.focusArea = focusArea;
    this.layer = document.getElementById("campus-indoor");
    this.navigation = document.getElementById("indoor-navigation");
    this.detail = document.getElementById("indoor-point-detail");
    this.rooms = [...document.querySelectorAll("[data-room-code]")].map((el) => ({
      place: el.closest("[data-detail]").dataset.detail,
      code: el.dataset.roomCode,
      floor: Number(el.dataset.roomFloor),
      capacity: Number(el.dataset.roomCapacity),
      equipment: el.dataset.roomEquipment,
    }));
    document.getElementById("indoor-back").onclick = () => this.close();
    document.getElementById("indoor-route").onclick = () => this.route();
    document.addEventListener("click", (e) => {
      const enter = e.target.closest("[data-enter]"),
        room = e.target.closest("[data-open-room]");
      if (enter) this.open(enter.dataset.enter);
      if (room) {
        const r = this.rooms.find(
          (r) => r.place === room.dataset.roomPlace && r.code === room.dataset.openRoom,
        );
        if (r) this.open(r.place, r.floor, r.code);
      }
      const point = e.target.closest("[data-indoor-point]");
      if (point) {
        e.preventDefault();
        if (!this.suppressed()) this.pick(point.dataset.indoorPoint);
      }
    });
  }
  node(tag, attrs = {}, label, parent = this.layer) {
    const el = document.createElementNS(ns, tag);
    Object.entries(attrs).forEach(([k, v]) => el.setAttribute(k, v));
    if (label) el.textContent = label;
    parent.append(el);
    return el;
  }
  updateUrl(room = "", point = "") {
    const u = new URL(location.href);
    u.searchParams.delete("q");
    u.searchParams.delete("poi");
    u.searchParams.set("place", this.place.dataset.place);
    u.searchParams.set("floor", this.floor);
    u.searchParams.set("mode", "inside");
    if (room) u.searchParams.set("room", room);
    else u.searchParams.delete("room");
    if (point) u.searchParams.set("point", point);
    else u.searchParams.delete("point");
    history.pushState({}, "", u);
  }
  open(id, floor = 0, room = "", push = true) {
    const place = this.places.find((p) => p.dataset.place === id);
    if (!place) return;
    const code = place.dataset.code,
      count = floorCounts[code];
    if (!count) return;
    floor = Number(floor);
    if (!Number.isInteger(floor) || floor < 0 || floor >= count) floor = 0;
    this.place = place;
    this.floor = floor;
    this.plan = createFloorPlan(
      code,
      floor,
      this.rooms.filter((r) => r.place === id),
    );
    this.selectPlace(id, false);
    this.active = true;
    this.navigation.hidden = false;
    this.layer.removeAttribute("hidden");
    ["campus-landscape", "campus-buildings", "campus-amenities", "campus-pin"].forEach(
      (id) => (document.getElementById(id).style.display = "none"),
    );
    document.getElementById("indoor-title").textContent = place.getAttribute("aria-label");
    this.svg.setAttribute(
      "aria-label",
      `${place.getAttribute("aria-label")} · ${this.plan.outdoors ? "Chi tiết khu vực" : floor === 0 ? "Tầng trệt" : `Tầng ${floor}`}`,
    );
    this.svg.closest(".campus-map-card").classList.add("is-indoors");
    this.legend(true);
    const floors = document.getElementById("indoor-floors");
    floors.replaceChildren();
    for (let i = 0; i < count; i++) {
      const b = document.createElement("button");
      b.type = "button";
      b.textContent = this.plan.outdoors ? "Chi tiết khu vực" : i === 0 ? "Tầng trệt" : `Tầng ${i}`;
      b.setAttribute("aria-pressed", String(i === floor));
      b.onclick = () => this.open(id, i);
      floors.append(b);
    }
    document.querySelector(".campus-map-heading span").textContent = this.plan.outdoors
      ? "Chi tiết khu vực · Chọn vị trí để xem thông tin"
      : `${count} tầng · Chọn tầng và phòng bên dưới`;
    document.querySelectorAll("[data-room-code]").forEach((el) => el.classList.remove("active"));
    this.paint();
    this.reset();
    this.detail.hidden = true;
    if (push) this.updateUrl(room);
    if (room && this.plan.items.some((p) => p.id === room)) this.pick(room, false);
    document.getElementById("map-status").textContent =
      `Đang xem ${this.svg.getAttribute("aria-label")}. Chọn phòng hoặc tiện ích để xem chi tiết.`;
  }
  close(push = true) {
    document.querySelector(".campus-map-heading span").textContent =
      `${this.places.length} địa điểm · Kéo để di chuyển`;
    this.active = false;
    this.navigation.hidden = true;
    this.layer.setAttribute("hidden", "");
    this.detail.hidden = true;
    ["campus-landscape", "campus-buildings", "campus-amenities", "campus-pin"].forEach(
      (id) => (document.getElementById(id).style.display = ""),
    );
    this.svg.closest(".campus-map-card").classList.remove("is-indoors");
    this.legend(false);
    this.svg.setAttribute("aria-label", "Bản đồ khuôn viên MyHug");
    this.reset();
    if (push) {
      const u = new URL(location.href);
      ["floor", "mode", "room", "poi", "point", "q"].forEach((k) => u.searchParams.delete(k));
      if (this.place) u.searchParams.set("place", this.place.dataset.place);
      history.pushState({}, "", u);
    }
  }
  legend(inside) {
    const labels = inside
      ? ["Phòng / khu chức năng", "Quầy dịch vụ", "WC / nước uống", "Hành lang"]
      : ["Tòa học", "Dịch vụ", "Cây xanh", "Lối đi"];
    [...document.querySelectorAll(".campus-map-legend>span")].slice(0, 4).forEach((el, i) => {
      el.lastChild.textContent = labels[i];
    });
  }
  paint() {
    this.layer.replaceChildren();
    this.node("rect", { width: 1200, height: 850, fill: "#f4f5f4" });
    this.node(
      "text",
      { x: 80, y: 90, class: "indoor-map-title" },
      this.place.getAttribute("aria-label"),
    );
    this.node(
      "text",
      { x: 80, y: 120, class: "indoor-map-subtitle" },
      this.plan.outdoors
        ? "Bố trí khu vực · MyHug"
        : `${this.floor === 0 ? "Tầng trệt" : `Tầng ${this.floor}`} · Chọn phòng để xem công năng và lối đi`,
    );
    this.node("rect", {
      x: 80,
      y: 160,
      width: 1040,
      height: 500,
      rx: 4,
      fill: "#fff",
      stroke: "#687d89",
      "stroke-width": 5,
    });
    this.node("rect", { x: 85, y: 382, width: 1030, height: 76, fill: "#ece9df" });
    this.node("rect", {
      x: 550,
      y: 420,
      width: 100,
      height: this.plan.entrance ? 280 : 238,
      fill: "#ece9df",
    });
    this.node(
      "text",
      { x: 590, y: 444, "text-anchor": "middle", class: "indoor-corridor-label" },
      this.plan.outdoors ? "LỐI ĐI NỘI BỘ" : "HÀNH LANG",
    );
    if (!this.plan.outdoors) {
      if (this.plan.entrance) {
        this.node("path", { d: "M553 660H647", stroke: "#ece9df", "stroke-width": 9 });
        this.node("path", {
          "data-main-entrance": "true",
          d: "M550 660V706H650V660",
          fill: "#ece9df",
          stroke: "#687d89",
          "stroke-width": 4,
        });
        this.node("path", { d: "M570 706H630", stroke: "#fff", "stroke-width": 8 });
        this.node(
          "text",
          { x: 600, y: 742, "text-anchor": "middle", class: "indoor-map-subtitle" },
          "↑ LỐI VÀO TỪ KHUÔN VIÊN · TẦNG TRỆT",
        );
      } else {
        this.node("path", {
          "data-sealed-facade": "true",
          d: "M550 660H650",
          stroke: "#687d89",
          "stroke-width": 5,
        });
        this.node(
          "text",
          { x: 600, y: 600, "text-anchor": "middle", class: "indoor-map-subtitle" },
          "SẢNH TẦNG",
        );
        this.node(
          "text",
          { x: 600, y: 742, "text-anchor": "middle", class: "indoor-map-subtitle" },
          "Di chuyển giữa các tầng bằng thang bộ hoặc thang máy trong tòa",
        );
      }
      // Windows on the facade, with a short offset from each enclosing wall.
      [290, 350, 410, 470, 610, 670, 730, 790].forEach((x) =>
        this.node("path", { d: `M${x} 161h35`, stroke: "#81b2ce", "stroke-width": 7 }),
      );
    }
    this.plan.items.forEach((item) => this.paintItem(item));
    this.routeLayer = this.node("g", { "aria-hidden": "true", class: "indoor-route-line" });
    this.node(
      "text",
      { x: 80, y: 802, class: "indoor-map-subtitle" },
      "Mặt bằng giả định · Vị trí minh họa, không phải bản vẽ xây dựng",
    );
  }
  paintItem(item) {
    const g = this.node("a", {
      href: "#indoor-point-detail",
      "data-indoor-point": item.id,
      "aria-label": item.name,
      class: `indoor-room indoor-${item.type}`,
    });
    this.node("title", {}, item.name, g);
    this.node(
      "rect",
      { x: item.x, y: item.y, width: item.w, height: item.h, rx: 2, class: "indoor-area" },
      null,
      g,
    );
    this.furniture(item, g);
    const short = item.w < 60;
    const label = this.node(
      "text",
      {
        x: item.x + item.w / 2,
        y: item.y + (short ? item.h / 2 + 5 : 30),
        "text-anchor": "middle",
        class: "indoor-room-label",
      },
      null,
      g,
    );
    const words = (short ? (item.type === "water" ? "N" : "↗") : item.name).split(" "),
      lines = [""],
      limit = Math.max(8, Math.floor(item.w / 9) - 2);
    words.forEach((word) => {
      const i = lines.length - 1;
      if (lines[i] && (lines[i] + " " + word).length > limit) lines.push(word);
      else lines[i] += (lines[i] ? " " : "") + word;
    });
    lines.forEach((line, i) =>
      this.node("tspan", { x: item.x + item.w / 2, dy: i ? 19 : 0 }, line, label),
    );
    if (item.academic)
      this.node(
        "text",
        {
          x: item.x + item.w / 2,
          y: item.y + 51,
          "text-anchor": "middle",
          class: "indoor-capacity",
        },
        `${item.capacity} chỗ · ${item.code || item.id}`,
        g,
      );
    if (item.door && !short) {
      const [x, y] = item.door,
        up = y === item.y;
      this.node("path", { d: `M${x - 14} ${y}h28`, stroke: "#fff", "stroke-width": 7 }, null, g);
      this.node(
        "path",
        {
          d: `M${x - 14} ${y}v${up ? 28 : -28}a28 28 0 0 ${up ? 0 : 1} 28 ${up ? -28 : 28}`,
          fill: "none",
          stroke: "#95a4ad",
          "stroke-width": 1.5,
        },
        null,
        g,
      );
    }
  }
  furniture(p, g) {
    const r = (x, y, w, h, fill = "#ccd7dd") =>
      this.node(
        "rect",
        {
          x,
          y,
          width: w,
          height: h,
          rx: 2,
          fill,
          stroke: "#a6b6bf",
          "stroke-width": 1,
          "pointer-events": "none",
        },
        null,
        g,
      );
    const line = (d) =>
      this.node(
        "path",
        { d, fill: "none", stroke: "#9eaeb5", "stroke-width": 1.5, "pointer-events": "none" },
        null,
        g,
      );
    if (["classroom", "study", "dining"].includes(p.type)) {
      if (p.type === "classroom") {
        r(p.x + 40, p.y + 62, p.w - 80, 6, "#73978d");
        r(p.x + p.w - 67, p.y + 76, 35, 17);
      }
      const rows = p.type === "classroom" ? 3 : 2,
        cols = p.w > 250 ? 4 : 2;
      for (let i = 0; i < rows; i++)
        for (let j = 0; j < cols; j++) {
          const x = p.x + 30 + (j * (p.w - 50)) / cols,
            y = p.y + 85 + i * 29;
          r(x, y, 30, 16, p.type === "dining" ? "#ded0b9" : "#c5d6df");
          r(x + 6, y + 18, 17, 7, "#e6ebeb");
        }
    } else if (p.type === "stairs") {
      for (let i = 0; i < 8; i++) line(`M${p.x + 22} ${p.y + 65 + i * 12}h${p.w - 44}`);
      if (this.floor < floorCounts[this.plan.code] - 1)
        line(`M${p.x + p.w / 2 - 9} ${p.y + 165}v-90l-7 10m7-10 7 10`);
      if (this.floor > 0) line(`M${p.x + p.w / 2 + 9} ${p.y + 75}v90l-7-10m7 10 7-10`);
    } else if (p.type === "lift") {
      r(p.x + 20, p.y + 61, p.w - 40, 76, "#d5dde4");
      line(`M${p.x + p.w / 2} ${p.y + 61}v76`);
    } else if (p.type === "wc") {
      for (let i = 0; i < 3; i++) {
        r(p.x + 16 + i * 50, p.y + 68, 40, 58, "#edf0ef");
        this.node(
          "ellipse",
          {
            cx: p.x + 36 + i * 50,
            cy: p.y + 94,
            rx: 9,
            ry: 13,
            fill: "#bacbcf",
            "pointer-events": "none",
          },
          null,
          g,
        );
      }
      r(p.x + 20, p.y + 150, p.w - 40, 16, "#b8d5d7");
    } else if (p.type === "shelves") {
      for (let i = 0; i < 4; i++)
        r(p.x + 25 + (i * (p.w - 40)) / 4, p.y + 65, 14, p.h - 90, "#d2c4ab");
    } else if (p.type === "counter") {
      r(p.x + 30, p.y + 75, p.w - 60, 25, "#c6cdbd");
      for (let i = 0; i < 3; i++) {
        r(p.x + 35 + (i * (p.w - 60)) / 3, p.y + 112, 23, 22, "#dde2e3");
        r(p.x + 35 + (i * (p.w - 60)) / 3, p.y + 56, 23, 14, "#9fb6bf");
      }
    } else if (p.type === "field") {
      this.node(
        "rect",
        {
          x: p.x + 15,
          y: p.y + 53,
          width: p.w - 30,
          height: p.h - 70,
          fill: "none",
          stroke: "#fff",
          "stroke-width": 2,
        },
        null,
        g,
      );
      line(`M${p.x + p.w / 2} ${p.y + 53}V${p.y + p.h - 17}`);
      this.node(
        "circle",
        {
          cx: p.x + p.w / 2,
          cy: p.y + (p.h + 36) / 2,
          r: 27,
          fill: "none",
          stroke: "#fff",
          "stroke-width": 2,
        },
        null,
        g,
      );
    } else if (p.type === "parking") {
      for (let i = 0; i < Math.floor(p.w / 45); i++) {
        r(p.x + 15 + i * 42, p.y + 60, 28, 40, i % 2 ? "#b9c9ce" : "#c9d4c3");
        line(`M${p.x + 10 + i * 42} ${p.y + 55}v55`);
      }
    } else if (["office", "medical", "kitchen"].includes(p.type)) {
      r(p.x + 20, p.y + 65, p.w - 40, 26, p.type === "medical" ? "#c0d8ce" : "#d4cbbd");
      r(p.x + 25, p.y + 110, 35, 25);
      if (p.w > 200) r(p.x + p.w - 70, p.y + 110, 35, 25);
    }
  }
  pick(id, push = true) {
    const item = this.plan.items.find((p) => p.id === id);
    if (!item) return;
    this.selected = item;
    this.routeLayer.replaceChildren();
    this.layer
      .querySelectorAll("[data-indoor-point]")
      .forEach((n) => n.classList.toggle("is-picked", n.dataset.indoorPoint === id));
    this.detail.hidden = false;
    document.getElementById("indoor-point-type").textContent =
      `${this.place.getAttribute("aria-label")} · ${this.plan.outdoors ? "Ngoài trời" : this.floor === 0 ? "Tầng trệt" : `Tầng ${this.floor}`}`;
    document.getElementById("indoor-point-name").textContent = item.name;
    document.getElementById("indoor-point-description").textContent = item.description;
    document.getElementById("indoor-point-meta").textContent = item.academic
      ? `${item.capacity} chỗ · Phòng có trong dữ liệu lịch học`
      : "Vị trí thuộc mặt bằng mô phỏng MyHug";
    document.getElementById("indoor-route-note").textContent = "";
    let travel = document.getElementById("indoor-travel");
    if (!travel) {
      travel = document.createElement("div");
      travel.id = "indoor-travel";
      travel.className = "indoor-floors";
      this.detail.append(travel);
    }
    travel.replaceChildren();
    if (item.links) {
      for (const f of item.links) {
        const b = document.createElement("button");
        b.type = "button";
        b.textContent =
          f === 0 ? "Xuống tầng trệt" : `${f > this.floor ? "Lên" : "Xuống"} tầng ${f}`;
        b.onclick = () => {
          this.open(this.place.dataset.place, f, "", false);
          this.pick(item.id);
        };
        travel.append(b);
      }
    }
    document.getElementById("indoor-route").hidden = this.plan.outdoors;
    if (window.matchMedia("(max-width:560px)").matches) this.focusArea(item);
    document
      .querySelectorAll("[data-room-code]")
      .forEach((el) =>
        el.classList.toggle(
          "active",
          el.dataset.roomCode === id &&
            el.closest("[data-detail]").dataset.detail === this.place.dataset.place,
        ),
      );
    if (push) this.updateUrl(item.academic ? item.id : "", item.id);
  }
  route() {
    if (!this.selected?.door) return;
    this.routeLayer.replaceChildren();
    const [x, y] = this.selected.door;
    const from = new URL(location.href).searchParams.get("from");
    const origin = this.plan.items.find((item) => item.academic && item.id === from && item.door);
    const start = origin ? origin.door : this.floor === 0 ? [600, 690] : [170, 460];
    this.node(
      "path",
      {
        d: `M${start[0]} ${start[1]}V420H${x}V${y}`,
        fill: "none",
        stroke: "#2863bd",
        "stroke-width": 7,
        "stroke-linejoin": "round",
        "stroke-linecap": "round",
      },
      null,
      this.routeLayer,
    );
    this.node(
      "circle",
      { cx: start[0], cy: start[1], r: 10, fill: "#fff", stroke: "#2863bd", "stroke-width": 4 },
      null,
      this.routeLayer,
    );
    this.node(
      "circle",
      { cx: x, cy: y, r: 9, fill: "#2863bd", stroke: "#fff", "stroke-width": 3 },
      null,
      this.routeLayer,
    );
    document.getElementById("indoor-route-note").textContent = origin
      ? `Lối đi từ ${origin.name} qua hành lang đến ${this.selected.name}.`
      : this.floor === 0
        ? "Lối đi minh họa từ sảnh vào qua hành lang đến cửa phòng."
        : "Lối đi minh họa từ sảnh thang máy qua hành lang đến cửa phòng. Chọn Tầng trệt để xem lối vào tòa.";
    if (window.matchMedia("(max-width:560px)").matches) {
      this.focusArea({
        x: Math.min(start[0], x),
        y: Math.min(420, y),
        w: Math.abs(start[0] - x),
        h: Math.max(start[1], y) - Math.min(420, y),
      });
      this.svg.closest(".campus-viewport").scrollIntoView({
        block: "center",
        behavior: window.matchMedia("(prefers-reduced-motion:reduce)").matches ? "auto" : "smooth",
      });
    }
  }
}
