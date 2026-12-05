import { CampusInteriors } from "./campus-interiors.js";
/* Campus geometry is illustrative; academic records and place details come from the server. */
(() => {
  "use strict";
  const svg = document.getElementById("campus-canvas");
  if (!svg) return;
  const viewport = document.getElementById("campus-viewport");
  const landscape = document.getElementById("campus-landscape");
  const pin = document.getElementById("campus-pin");
  const places = [...svg.querySelectorAll("[data-place]")];
  const layout = {
    A: [130, 120],
    B: [505, 120],
    C: [880, 120],
    LIB: [130, 375],
    HUB: [505, 375],
    D: [880, 375],
    SPORT: [130, 610],
    CAFE: [505, 610],
    PARK: [880, 610],
    GATE: [505, 775],
  };
  const ns = "http://www.w3.org/2000/svg";
  function draw(tag, attrs, parent = landscape, label) {
    const el = document.createElementNS(ns, tag);
    Object.entries(attrs).forEach(([k, v]) => el.setAttribute(k, v));
    if (label) el.textContent = label;
    parent.append(el);
    return el;
  }
  // Roads, pavements and landscaped courtyards are deliberately separate layers.
  draw("rect", { width: 1200, height: 850, fill: "#edf0e9" });
  draw("path", { d: "M30 38H1170V752H30Z", fill: "#e0e8d8", stroke: "#b9c9af", "stroke-width": 2 });
  draw("path", {
    d: "M78 80H1122V740H78Z",
    fill: "none",
    stroke: "#c8ceca",
    "stroke-width": 38,
    "stroke-linejoin": "round",
  });
  draw("path", {
    d: "M78 80H1122V740H78Z",
    fill: "none",
    stroke: "#f6f6ef",
    "stroke-width": 2,
    "stroke-dasharray": "14 12",
  });
  draw("path", { d: "M600 850V735H1200", fill: "none", stroke: "#bec6c4", "stroke-width": 48 });
  draw("path", {
    d: "M600 850V735H1200",
    fill: "none",
    stroke: "#f7f7ee",
    "stroke-width": 2,
    "stroke-dasharray": "14 12",
  });
  // The pedestrian spines connect every entrance without crossing a building.
  draw("path", {
    d: "M400 80V740M800 80V740M80 292H1120M80 545H1120M600 725V775",
    fill: "none",
    stroke: "#d5cbb4",
    "stroke-width": 24,
    "stroke-linejoin": "round",
  });
  draw("path", {
    d: "M400 80V740M800 80V740M80 292H1120M80 545H1120M600 725V775",
    fill: "none",
    stroke: "#f4eddd",
    "stroke-width": 20,
    "stroke-linejoin": "round",
  });
  [225, 600, 975].forEach((x) =>
    [220, 475, 710].forEach((y) =>
      draw("path", {
        d: `M${x} ${y}V${y < 300 ? 292 : y < 500 ? 545 : 735}`,
        stroke: "#ede5d2",
        "stroke-width": 16,
        fill: "none",
      }),
    ),
  );
  draw("rect", { x: 456, y: 316, width: 288, height: 37, rx: 15, fill: "#e9e2ce" });
  draw(
    "text",
    { x: 600, y: 340, "text-anchor": "middle", class: "campus-land-label" },
    landscape,
    "QUẢNG TRƯỜNG SINH VIÊN",
  );
  draw("circle", {
    cx: 600,
    cy: 292,
    r: 22,
    fill: "#b4cdd0",
    stroke: "#faf8ed",
    "stroke-width": 6,
  });
  draw("circle", { cx: 600, cy: 292, r: 8, fill: "#e5f0ee" });
  draw(
    "text",
    { x: 600, y: 52, "text-anchor": "middle", class: "campus-land-label" },
    landscape,
    "ĐẠI HỌC MYHUG",
  );
  draw(
    "text",
    { x: 285, y: 812, "text-anchor": "middle", class: "campus-land-label" },
    landscape,
    "ĐƯỜNG VÀO KHUÔN VIÊN",
  );
  draw(
    "text",
    { x: 966, y: 793, "text-anchor": "middle", class: "campus-land-label" },
    landscape,
    "LỐI VÀO BÃI XE →",
  );
  // Repeated tree symbols, seating and bicycle racks keep the map lightweight.
  function tree(x, y, r = 12) {
    draw("circle", { cx: x + 2, cy: y + 3, r: r + 2, fill: "#526c4b18" });
    draw("circle", { cx: x, cy: y, r, fill: "#b4cda5", stroke: "#91b181", "stroke-width": 1 });
    draw("circle", { cx: x - 3, cy: y - 3, r: r * 0.5, fill: "#c3d9b7" });
  }
  [115, 165, 215, 265, 315, 460, 510, 690, 740, 865, 915, 965, 1015, 1065].forEach((x) =>
    tree(x, 52, 10),
  );
  [120, 170, 225, 350, 425, 485, 710].forEach((y) => {
    tree(40, y, 10);
    tree(1158, y, 10);
  });
  [350, 448, 750, 845].forEach((x) => [140, 195, 350, 415, 615, 680].forEach((y) => tree(x, y)));
  [155, 290, 525, 675, 900, 1040].forEach((x) => {
    tree(x, 257, 9);
    tree(x, 510, 9);
  });
  [360, 705, 850].forEach((x) =>
    [320, 570].forEach((y) => draw("rect", { x, y, width: 28, height: 7, rx: 2, fill: "#b5a48c" })),
  );
  // Crosswalk outside the pedestrian entrance.
  for (let x = 566; x <= 626; x += 12)
    draw("rect", { x, y: 725, width: 7, height: 25, fill: "#f6f6ef" });
  places.forEach((el) => {
    const [x, y] = layout[el.dataset.code] || [100, 100];
    el.setAttribute("transform", `translate(${x} ${y})`);
    if (el.dataset.code === "GATE") {
      el.querySelectorAll("rect").forEach((r) => r.setAttribute("height", 45));
      el.querySelector(".campus-roof-line").setAttribute("d", "M12 8H178");
      el.querySelector(".campus-building-code").setAttribute("y", 24);
      el.querySelector(".campus-building-code").style.fontSize = "15px";
      el.querySelector(".campus-building-name").setAttribute("y", 40);
      el.querySelector(".campus-entry").setAttribute("cy", 0);
    }
    if (el.dataset.code === "SPORT") {
      draw(
        "rect",
        {
          x: 12,
          y: 12,
          width: 166,
          height: 76,
          fill: "none",
          stroke: "#eaf3e4",
          "stroke-width": 2,
        },
        el,
      );
      draw(
        "path",
        {
          d: "M95 12V88M12 32H35V68H12M178 32H155V68H178",
          fill: "none",
          stroke: "#eaf3e4",
          "stroke-width": 2,
        },
        el,
      );
      draw(
        "circle",
        { cx: 95, cy: 50, r: 18, fill: "none", stroke: "#eaf3e4", "stroke-width": 2 },
        el,
      );
      el.querySelector(".campus-building-code").setAttribute("y", -12);
      el.querySelector(".campus-building-code").style.fontSize = "15px";
      el.querySelector(".campus-building-name").setAttribute("y", 121);
    }
    if (el.dataset.code === "PARK") {
      for (let i = 0; i < 8; i++) {
        draw(
          "rect",
          {
            x: 10 + i * 22,
            y: 10,
            width: 16,
            height: 21,
            rx: 2,
            fill: i % 2 ? "#a7b5c1" : "#abbeb4",
          },
          el,
        );
        draw("path", { d: `M${8 + i * 22} 7v27`, stroke: "#fff", "stroke-width": 2 }, el);
      }
      el.querySelector(".campus-building-code").setAttribute("y", 59);
      el.querySelector(".campus-building-name").setAttribute("y", 80);
    }
  });
  let view = { x: 0, y: 0, w: 1200, h: 850 };
  function render() {
    view.x = Math.max(-120, Math.min(1320 - view.w, view.x));
    view.y = Math.max(-85, Math.min(935 - view.h, view.y));
    svg.setAttribute("viewBox", `${view.x} ${view.y} ${view.w} ${view.h}`);
    document.getElementById("map-zoom").value = `${Math.round(120000 / view.w)}%`;
  }
  function zoom(factor, point) {
    const old = view.w,
      next = Math.max(300, Math.min(1200, old / factor));
    const p = point || { x: view.x + view.w / 2, y: view.y + view.h / 2 };
    view.x = p.x - ((p.x - view.x) * next) / old;
    view.y = p.y - ((p.y - view.y) * next) / old;
    view.w = next;
    view.h = (next * 850) / 1200;
    render();
  }
  function svgPoint(x, y) {
    const p = new DOMPoint(x, y);
    return p.matrixTransform(svg.getScreenCTM().inverse());
  }
  function focusPlace(id) {
    const el = places.find((p) => p.dataset.place === id);
    if (!el) return;
    const [x, y] = layout[el.dataset.code];
    view = { x: x + 95 - 300, y: y + 50 - 212.5, w: 600, h: 425 };
    render();
  }
  function select(id, push = true, focus = false) {
    const el = places.find((p) => p.dataset.place === id);
    if (!el) return;
    places.forEach((p) => {
      p.classList.toggle("is-selected", p === el);
      p.setAttribute("aria-current", p === el ? "location" : "false");
    });
    document.querySelectorAll("[data-detail]").forEach((d) => (d.hidden = d.dataset.detail !== id));
    document
      .querySelectorAll("[data-select]")
      .forEach((d) => d.classList.toggle("active", d.dataset.select === id));
    const [x, y] = layout[el.dataset.code];
    pin.setAttribute("transform", `translate(${x + 95} ${y - 25})`);
    pin.style.display = "";
    document.getElementById("map-status").textContent =
      `Đã chọn ${el.getAttribute("aria-label")}. Thông tin địa điểm ở bên dưới bản đồ.`;
    if (push) {
      const u = new URL(el.href.baseVal, location.origin);
      history.pushState({ place: id }, "", u);
    }
    if (focus) focusPlace(id);
  }
  let suppressClick = false;
  const resetView = () => {
    view = { x: 0, y: 0, w: 1200, h: 850 };
    render();
  };
  const indoor = new CampusInteriors({
    svg,
    places,
    reset: resetView,
    selectPlace: select,
    suppressed: () => suppressClick,
    focusArea: (item) => {
      const w = Math.max(600, Math.min(1200, item.w + 160)),
        h = (w * 850) / 1200;
      view = { x: item.x + item.w / 2 - w / 2, y: item.y + item.h / 2 - h / 2, w, h };
      render();
    },
  });
  const amenities = [
    [
      "bus",
      "Xe buýt",
      1100,
      815,
      "Điểm đón xe buýt giả định bên ngoài cổng. Không có dữ liệu giờ xe trực tiếp.",
    ],
    [
      "assembly",
      "Tập kết",
      345,
      580,
      "Khu vực sân trống phía tây, dùng làm điểm hẹn và tập kết trong bố trí giả định.",
    ],
    ["atm", "ATM", 850, 495, "Điểm dịch vụ ATM cạnh lối đi phía đông trung tâm hỗ trợ."],
    ["seating", "Ghế nghỉ", 455, 495, "Khu nghỉ giữa các ca học, cạnh trung tâm hỗ trợ sinh viên."],
    ["bike", "Xe đạp", 300, 775, "Giá xe đạp gần cổng, nối với lối đi bộ vào trường."],
  ];
  const amenityLayer = document.getElementById("campus-amenities");
  amenities.forEach(([id, name, x, y, description]) => {
    const a = draw(
      "a",
      {
        href: "#indoor-point-detail",
        "data-amenity": id,
        "aria-label": name,
        class: "campus-amenity",
      },
      amenityLayer,
    );
    draw(
      "rect",
      {
        x: x - 16,
        y: y - 16,
        width: 110,
        height: 32,
        fill: "transparent",
        "pointer-events": "all",
      },
      a,
    );
    draw("circle", { cx: x, cy: y, r: 12, fill: "#fff", stroke: "#66857a", "stroke-width": 2 }, a);
    draw(
      "text",
      { x, y: y + 4, "text-anchor": "middle", "font-size": 11, fill: "#48695b" },
      a,
      "i",
    );
    draw("text", { x: x + 18, y: y + 4, "font-size": 12, fill: "#48695b" }, a, name);
    a.addEventListener("click", (e) => {
      e.preventDefault();
      if (!suppressClick) showAmenity(id);
    });
  });
  function showAmenity(id) {
    const item = amenities.find((a) => a[0] === id);
    if (!item) return;
    const [, name, x, y, description] = item;
    document.getElementById("indoor-point-detail").hidden = false;
    document.getElementById("indoor-point-type").textContent = "Tiện ích khuôn viên";
    document.getElementById("indoor-point-name").textContent = name;
    document.getElementById("indoor-point-description").textContent = description;
    document.getElementById("indoor-point-meta").textContent = "Vị trí mô phỏng · MyHug";
    document.getElementById("indoor-route").hidden = true;
    document.getElementById("indoor-route-note").textContent = "";
    document.getElementById("indoor-travel")?.replaceChildren();
    pin.setAttribute("transform", `translate(${x} ${y - 25})`);
    pin.style.display = "";
  }

  document.addEventListener("click", (e) => {
    const a = e.target.closest("[data-place],[data-select]");
    if (a && !e.ctrlKey && !e.metaKey && !e.shiftKey && e.button === 0) {
      e.preventDefault();
      if (!suppressClick) indoor.open(a.dataset.place || a.dataset.select);
    }
    const b = e.target.closest("[data-focus]");
    if (b) {
      indoor.close();
      focusPlace(b.dataset.focus);
    }
  });
  window.addEventListener("popstate", () => {
    const u = new URL(location.href),
      id = u.searchParams.get("place");
    const room = u.searchParams.get("room"),
      floor = u.searchParams.get("floor");
    if (u.searchParams.get("mode") === "inside" && id) {
      indoor.open(id, Number(floor || 0), room || "", false);
      if (u.searchParams.get("point")) indoor.pick(u.searchParams.get("point"), false);
    } else if (id) {
      indoor.close(false);
      select(id, false);
    } else location.reload();
  });
  document.getElementById("map-zoom-in").onclick = () => zoom(1.3);
  document.getElementById("map-zoom-out").onclick = () => zoom(1 / 1.3);
  document.getElementById("map-reset").onclick = () => {
    view = { x: 0, y: 0, w: 1200, h: 850 };
    render();
  };
  viewport.addEventListener(
    "wheel",
    (e) => {
      if (e.ctrlKey || e.metaKey) {
        e.preventDefault();
        zoom(Math.exp(-e.deltaY * 0.002), svgPoint(e.clientX, e.clientY));
      }
    },
    { passive: false },
  );
  const pointers = new Map();
  let gesture = null;
  function startGesture() {
    const ps = [...pointers.values()];
    gesture =
      ps.length > 1
        ? { distance: Math.hypot(ps[0].x - ps[1].x, ps[0].y - ps[1].y), view: { ...view } }
        : { point: svgPoint(ps[0].x, ps[0].y), view: { ...view }, client: ps[0] };
  }
  svg.addEventListener("pointerdown", (e) => {
    if (e.button !== 0) return;
    pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
    suppressClick = false;
    startGesture();
  });
  window.addEventListener("pointermove", (e) => {
    if (!pointers.has(e.pointerId)) return;
    pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
    const ps = [...pointers.values()];
    if (ps.length > 1) {
      const distance = Math.hypot(ps[0].x - ps[1].x, ps[0].y - ps[1].y);
      view = { ...gesture.view };
      zoom(distance / Math.max(1, gesture.distance));
      suppressClick = true;
    } else if (gesture.point) {
      const point = svgPoint(e.clientX, e.clientY);
      if (Math.hypot(e.clientX - gesture.client.x, e.clientY - gesture.client.y) > 5) {
        suppressClick = true;
        viewport.classList.add("is-dragging");
      }
      if (suppressClick) {
        view.x += gesture.point.x - point.x;
        view.y += gesture.point.y - point.y;
        render();
      }
    }
  });
  function release(e) {
    pointers.delete(e.pointerId);
    if (pointers.size) startGesture();
    else {
      gesture = null;
      viewport.classList.remove("is-dragging");
      setTimeout(() => (suppressClick = false), 0);
    }
  }
  window.addEventListener("pointerup", release);
  window.addEventListener("pointercancel", release);
  window.addEventListener("blur", () => {
    pointers.clear();
    gesture = null;
    viewport.classList.remove("is-dragging");
  });
  viewport.addEventListener("keydown", (e) => {
    if (e.target !== viewport) return;
    const delta = view.w * 0.08;
    if (["+", "=", "-", "Home", "ArrowLeft", "ArrowRight", "ArrowUp", "ArrowDown"].includes(e.key))
      e.preventDefault();
    if (e.key === "+" || e.key === "=") zoom(1.3);
    if (e.key === "-") zoom(1 / 1.3);
    if (e.key === "Home") {
      view = { x: 0, y: 0, w: 1200, h: 850 };
      render();
    }
    if (e.key === "ArrowLeft") view.x -= delta;
    if (e.key === "ArrowRight") view.x += delta;
    if (e.key === "ArrowUp") view.y -= delta;
    if (e.key === "ArrowDown") view.y += delta;
    render();
  });
  const full = document.getElementById("map-fullscreen"),
    card = document.querySelector(".campus-map-card");
  if (!document.fullscreenEnabled) full.hidden = true;
  full.onclick = async () => {
    try {
      if (document.fullscreenElement) await document.exitFullscreen();
      else await card.requestFullscreen();
    } catch {
      document.getElementById("map-status").textContent =
        "Trình duyệt không cho phép mở toàn màn hình.";
    }
  };
  document.addEventListener("fullscreenchange", () => {
    const active = document.fullscreenElement === card;
    full.setAttribute("aria-label", active ? "Thoát toàn màn hình" : "Mở bản đồ toàn màn hình");
    full.textContent = active ? "×" : "⛶";
  });
  const chosen = places.find((p) => p.classList.contains("is-selected"));
  if (chosen) select(chosen.dataset.place, false);
  else pin.style.display = "none";
  const initialUrl = new URL(location.href),
    initialRoom = initialUrl.searchParams.get("room") || initialUrl.searchParams.get("q") || "";
  const targetRoom = indoor.rooms.find(
    (r) =>
      r.code.replaceAll("-", "").toLowerCase() === initialRoom.replaceAll("-", "").toLowerCase(),
  );
  if (chosen && targetRoom && targetRoom.place === chosen.dataset.place)
    indoor.open(targetRoom.place, targetRoom.floor, targetRoom.code, false);
  else if (chosen && initialUrl.searchParams.get("mode") === "inside")
    indoor.open(chosen.dataset.place, Number(initialUrl.searchParams.get("floor") || 0), "", false);
  if (indoor.active && initialUrl.searchParams.get("point"))
    indoor.pick(initialUrl.searchParams.get("point"), false);
  if (indoor.active && initialUrl.searchParams.get("route") === "1" && indoor.selected)
    indoor.route();
  if (!indoor.active && initialUrl.searchParams.get("poi"))
    showAmenity(initialUrl.searchParams.get("poi"));
  render();
})();
