"""Charts for the mod description. Reads inventory.csv / recipes.csv / memory.csv from the benchmark."""
import csv
import sys
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib.patches import FancyBboxPatch

BENCH = Path(sys.argv[1])
OUT = Path(sys.argv[2])
OUT.mkdir(parents=True, exist_ok=True)

# dark surface, reference palette slots 1-3 (validated all-pairs in dark mode)
SURFACE = "#191919"
TEXT = "#efefef"
TEXT2 = "#9c9c9c"
GRID = "#383838"
COLORS = {"AchiOpt 3.0": "#338ced", "Cerulean 2.0": "#e76624", "Vanilla": "#00a888",
          "Vanilla / Cerulean": "#00a888"}
FOOT = "Simulated player session, same event stream for every implementation. Trigger logic modelled from 26.1.2 bytecode and Cerulean 2.0.0 source; JDK 25."

plt.rcParams.update({
    "font.family": ["Segoe UI", "DejaVu Sans"],
    "font.size": 13,
    "text.color": TEXT,
    "axes.labelcolor": TEXT2,
    "xtick.color": TEXT2,
    "ytick.color": TEXT,
    "axes.edgecolor": GRID,
    "figure.facecolor": SURFACE,
    "axes.facecolor": SURFACE,
    "savefig.facecolor": SURFACE,
})


def read(name):
    with open(BENCH / name, newline="", encoding="utf-8") as f:
        return list(csv.DictReader(f))


def style(ax):
    for side in ("top", "right", "left"):
        ax.spines[side].set_visible(False)
    ax.spines["bottom"].set_color(GRID)
    ax.tick_params(axis="y", length=0)
    ax.tick_params(axis="x", colors=TEXT2)
    ax.xaxis.grid(True, color=GRID, linewidth=0.8)
    ax.set_axisbelow(True)


def hbars(ax, labels, values, fmt, title):
    y = list(range(len(labels)))[::-1]
    colors = [COLORS[l] for l in labels]
    bars = ax.barh(y, values, height=0.62, color=colors, edgecolor=SURFACE, linewidth=2)
    ax.set_yticks(y, labels)
    vmax = max(values)
    ax.set_xlim(0, vmax * 1.28)
    for b, v in zip(bars, values):
        ax.text(b.get_width() + vmax * 0.015, b.get_y() + b.get_height() / 2, fmt(v),
                va="center", ha="left", color=TEXT, fontsize=13, fontweight="bold")
    ax.set_title(title, loc="left", color=TEXT, fontsize=14, pad=10)
    style(ax)


def header(fig, title, subtitle):
    fig.text(0.03, 0.95, title, fontsize=20, fontweight="bold", color=TEXT, va="top")
    fig.text(0.03, 0.885, subtitle, fontsize=13, color=TEXT2, va="top")


def footer(fig, text=FOOT):
    fig.text(0.03, 0.025, text, fontsize=9.5, color=TEXT2, va="bottom")


def us(v):
    return f"{v:.2f} µs" if v < 10 else f"{v:,.0f} µs"


def thousands(ax):
    ax.xaxis.set_major_formatter(matplotlib.ticker.FuncFormatter(lambda v, _: f"{v:,.0f}"))


# ---------------------------------------------------------------- 1. cost per inventory change
inv = read("inventory.csv")
order = ["Vanilla", "Cerulean 2.0", "AchiOpt 3.0"]
fig, axes = plt.subplots(1, 2, figsize=(13, 5.6))
fig.subplots_adjust(left=0.13, right=0.97, top=0.74, bottom=0.17, wspace=0.42)
for ax, scen, title in zip(axes, ["vanilla", "modpack"], ["Vanilla advancements", "Large modpack"]):
    rows = {r["impl"]: r for r in inv if r["scenario"] == scen}
    crit = int(rows["Vanilla"]["criteria"])
    vals = [float(rows[i]["ns_per_event"]) / 1000 for i in order]
    hbars(ax, order, vals, us, f"{title} ({crit:,} inventory criteria)")
    thousands(ax)
    ax.set_xlabel("µs of server time per inventory change (lower is better)")
v = {r["scenario"]: r for r in inv if r["impl"] == "Vanilla"}
a = {r["scenario"]: r for r in inv if r["impl"] == "AchiOpt 3.0"}
speed_v = float(v["vanilla"]["ns_per_event"]) / float(a["vanilla"]["ns_per_event"])
speed_m = float(v["modpack"]["ns_per_event"]) / float(a["modpack"]["ns_per_event"])
c = {r["scenario"]: r for r in inv if r["impl"] == "Cerulean 2.0"}
speed_c = float(c["modpack"]["ns_per_event"]) / float(a["modpack"]["ns_per_event"])
header(fig, "Cost of one inventory change",
       f"Only the criteria that can match the changed item are tested: {speed_v:,.0f}x faster than vanilla "
       f"({speed_m:,.0f}x in a modpack), {speed_c:,.0f}x faster than Cerulean. No event is skipped.")
footer(fig)
fig.savefig(OUT / "achiopt-inventory-cost.png", dpi=110)
plt.close(fig)

# ---------------------------------------------------------------- 2. advancements granted
kinds = [("awarded_recipe", "Item unlocks\n(recipe advancements)"), ("awarded_count", "\"Obtain N of X\""),
         ("awarded_multi", "\"Have X and Y\""), ("awarded_slots", "Slot-count criteria")]
fig, ax = plt.subplots(figsize=(13, 5.8))
fig.subplots_adjust(left=0.07, right=0.97, top=0.72, bottom=0.2)
def total(impl, col):
    return sum(int(r[col]) for r in inv if r["impl"] == impl)


x = list(range(len(kinds)))
w = 0.26
for k, impl in enumerate(order):
    vals, labels = [], []
    for col, _ in kinds:
        base = total("Vanilla", col)
        got = total(impl, col)
        vals.append(100.0 * got / base if base else 100.0)
        labels.append(f"{got:,}/{base:,}")
    xs = [i + (k - 1) * w for i in x]
    bars = ax.bar(xs, vals, width=w, color=COLORS[impl], edgecolor=SURFACE, linewidth=2, label=impl)
    for b, val, lab in zip(bars, vals, labels):
        ax.text(b.get_x() + b.get_width() / 2, val + 1.5, lab, ha="center", va="bottom",
                color=TEXT, fontsize=10.5, fontweight="bold")
ax.set_xticks(x, [k[1] for k in kinds], color=TEXT)
ax.set_ylim(0, 118)
ax.set_ylabel("granted, % of vanilla")
for side in ("top", "right", "left"):
    ax.spines[side].set_visible(False)
ax.spines["bottom"].set_color(GRID)
ax.yaxis.grid(True, color=GRID, linewidth=0.8)
ax.tick_params(axis="y", length=0, colors=TEXT2)
ax.tick_params(axis="x", length=0)
ax.set_axisbelow(True)
leg = ax.legend(loc="upper left", bbox_to_anchor=(0.0, 1.13), ncol=3, frameon=False, fontsize=12)
for t in leg.get_texts():
    t.set_color(TEXT)
tot_c = total("Cerulean 2.0", "awarded")
tot_v = total("Vanilla", "awarded")
header(fig, "Advancements granted in the same sessions",
       f"Same pickups, same criteria. AchiOpt grants exactly what vanilla grants; Cerulean's skip counter and filters "
       f"miss {tot_v - tot_c:,} of {tot_v:,}.")
footer(fig, FOOT + " Both scenarios summed.")
fig.savefig(OUT / "achiopt-correctness.png", dpi=110)
plt.close(fig)

# ---------------------------------------------------------------- 3. recipe unlock burst
rec = read("recipes.csv")
fig, axes = plt.subplots(1, 2, figsize=(13, 5.0))
fig.subplots_adjust(left=0.17, right=0.97, top=0.72, bottom=0.2, wspace=0.5)
for ax, n in zip(axes, sorted({int(r["recipes"]) for r in rec})):
    rows = {r["impl"]: float(r["ms"]) for r in rec if int(r["recipes"]) == n}
    labels = ["Vanilla / Cerulean", "AchiOpt 3.0"]
    vals = [rows[l] for l in labels]
    hbars(ax, labels, vals, lambda v: f"{v:,.1f} ms" if v < 100 else f"{v:,.0f} ms",
          f"{n:,} recipes")
    thousands(ax)
    ax.set_xlabel("ms of server time (lower is better)")
rows = {(int(r["recipes"]), r["impl"]): float(r["ms"]) for r in rec}
big = max(int(r["recipes"]) for r in rec)
header(fig, "Unlocking every recipe at once",
       f"/recipe give @a *, join rewards, quest rewards: a {rows[(big, 'Vanilla / Cerulean')] / 1000:,.1f} s freeze becomes "
       f"{rows[(big, 'AchiOpt 3.0')]:,.0f} ms with {big:,} recipes. Cerulean does not touch this trigger.")
footer(fig, "Simulated: one player unlocks every recipe while one recipe advancement per recipe is pending. "
            "Trigger logic modelled from 26.1.2 bytecode; JDK 25.")
fig.savefig(OUT / "achiopt-recipe-unlock.png", dpi=110)
plt.close(fig)

print("charts written to", OUT)
