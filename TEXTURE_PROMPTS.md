# پرامپت‌های ساخت تکسچر بازی Hill Climb 2 (مخصوص Nano Banana 2.1 / Google AI Studio)

این فایل شامل پرامپت‌های دقیق و یکدست (سبک گرافیکی Dark Alpine / Tactical Industrial Sci-Fi مطابق تصویر مرجع شما) برای ساخت تمام تکسچرهای بازی در **Google AI Studio (مدل Nano Banana 2.1)** است.

> **نکته جایگذاری در پروژه Android:**
> فایل‌های خروجی (PNG یا JPG) را با نام‌های پیشنهادی زیر در پوشه `app/src/main/res/drawable/` کپی کنید.

---

## ۱. پس‌زمینه‌ها (Backgrounds — نسبت تصویر `16:9` افقی)

### 1.1 پس‌زمینه کوهستان برفی شبانه (`img_bg_alpine_night`)
```text
2D side-scrolling off-road racing game background illustration, atmospheric moonlit arctic night sky transitioning from deep navy #0B1929 to misty steel blue #4E7F9C, large soft luminous glowing full moon centered behind subtle clouds, multi-layered jagged snow-capped alpine mountain silhouettes with snowy ridges and soft falling snow particles, clean painterly vector game art style, wide 16:9 landscape composition, no vehicles, no characters, no UI, no text.
```

### 1.2 پس‌زمینه دشت و تپه‌های گرگ‌ومیش (`img_bg_countryside_dusk`)
```text
2D side-scrolling off-road racing game background illustration, crisp late-afternoon alpine valley sky with soft misty clouds and dramatic sunbeams, layered emerald pine hills and distant slate mountain silhouettes with atmospheric depth fog, clean painterly stylized 2D game art matching dark off-road trials racing games, 16:9 landscape, no cars, no UI, no text.
```

### 1.3 پس‌زمینه کویر و دره سرخ (`img_bg_desert_dusk`)
```text
2D side-scrolling off-road racing game background illustration, moody twilight desert canyon sky fading from deep indigo to glowing burnt amber and sunset orange at the horizon, dramatic layered red-rock mesas and jagged sandstone cliffs with warm golden rim light and atmospheric dust mist, painterly 2D game art style, 16:9 landscape, no vehicles, no UI, no text.
```

### 1.4 پس‌زمینه جنگل مه‌آلود شبانه (`img_bg_dark_forest`)
```text
2D side-scrolling off-road racing game background illustration, atmospheric misty midnight conifer forest, deep emerald-teal night sky with soft moonlight filtering through dense fog, layered dark pine silhouettes and distant jagged peaks, glowing subtle fireflies, painterly 2D game art style, 16:9 landscape, no vehicles, no UI, no text.
```

### 1.5 پس‌زمینه سطح ماه (`img_bg_lunar_crater`)
```text
2D side-scrolling off-road racing game background illustration, dramatic lunar horizon in deep space, starry obsidian sky with subtle cyan nebula haze, glowing detailed blue planet Earth high in the center sky, jagged silver-slate lunar crater ridges with crisp rim highlights, painterly 2D game art style, 16:9 landscape, no vehicles, no UI, no text.
```

---

## ۲. تکسچر زمین و صخره (Seamless Terrain Tiles — نسبت تصویر `1:1`)

### 2.1 بافت صخره یخی و اسلیت (`img_rock_strata_tile`)
```text
Seamless tileable 2D game terrain texture of dark faceted alpine cliff rocks and angular slate stone blocks (#1E2B38, #2F4154, #526A80), chiseled geometric rock faces with icy blue-white edge highlights and deep dark fissures, stylized painted 2D side-scrolling game art, orthographic flat view, no sky, no text.
```

### 2.2 بافت خاک و سنگ دره (`img_canyon_rock_tile`)
```text
Seamless tileable 2D game terrain texture of layered dark desert sandstone and canyon cliff strata (#3E2216, #6E3B23, #9C5A34), chiseled angular rock blocks with deep shadow cracks, stylized painted 2D game art, orthographic flat view, no sky, no text.
```

---

## ۳. خودروها و موتورها (Side-Profile Vehicle Sprites — نسبت `16:9`، پس‌زمینه سفید یا شفاف جهت برش)

### 3.1 موتور کراس تاکتیکی (`img_veh_motocross`)
```text
2D game sprite of an armored tactical motocross dirt bike in strict flat side profile facing right, matte gunmetal charcoal frame with glowing amber orange mechanical accents, detailed suspension forks, realistic dark mud-tread knobby tires, crisp dark outline, painted 2D trials racing game art style, isolated cleanly on solid pure white background #FFFFFF, no ground shadow, no text.
```

### 3.2 جیپ آفرود زره‌پوش (`img_veh_jeep`)
```text
2D game sprite of a rugged tactical off-road 4x4 hill climber jeep in strict flat side profile facing right, heavy steel rollcage, matte dark crimson and gunmetal body panels with glowing amber headlights and accent trim, visible coil-over shock absorbers, oversized chunky mud tires, painted 2D racing game art style, isolated cleanly on solid pure white background #FFFFFF, no text.
```

### 3.3 باگی شن‌نورد (`img_veh_buggy`)
```text
2D game sprite of a sleek tubular-frame tactical dune buggy in strict flat side profile facing right, dark metallic slate rollcage with glowing neon amber and emerald accent strips, exposed rear engine pipes, long-travel suspension arms, chunky knobby off-road tires, painted 2D racing game art style, isolated cleanly on solid pure white background #FFFFFF, no text.
```

### 3.4 خودروی اسپرت رالی (`img_veh_sports`)
```text
2D game sprite of an armored futuristic rally sports coupe in strict flat side profile facing right, matte cobalt and gunmetal carbon body with high GT rear wing, glowing amber LED headlight and trim, low-profile rally tires, painted 2D racing game art style, isolated cleanly on solid pure white background #FFFFFF, no text.
```

### 3.5 مانستر تراک (`img_veh_monster`)
```text
2D game sprite of a massive tactical monster truck in strict flat side profile facing right, lifted armored pickup cab in dark gunmetal with glowing orange racing stripes, heavy hydraulic lift struts and huge oversized deep-tread off-road tires, painted 2D racing game art style, isolated cleanly on solid pure white background #FFFFFF, no text.
```

---

## ۴. کاراکتر راننده و کلاه ایمنی (`1:1`)

### 4.1 کاراکتر راننده با کلاه تاکتیکی (`img_driver_rider`)
```text
2D game character sprite of an armored off-road motorcycle rider in strict side profile facing right, wearing matte black tactical riding suit with orange knee/shoulder armor pads and a sleek sci-fi motocross helmet with a glowing golden-amber visor, crouched driving pose, painted 2D game art style, isolated cleanly on solid pure white background #FFFFFF, no text.
```

### 4.2 آیکون کلاه ایمنی برای نوار پیشرفت (`img_icon_helmet`)
```text
2D game HUD icon of a sleek dark gunmetal motocross racing helmet facing right with a bright glowing amber-orange visor, bold metallic specular highlights, crisp dark outline, isolated on solid dark charcoal #121826 background, no text.
```

---

## ۵. دکمه‌ها، پدال‌ها و پنل‌های رابط کاربری (Tactical Gunmetal + Amber UI Kit)

### 5.1 پدال گاز و ترمز فلزی (`img_ui_pedals`)
```text
2D game UI asset sheet showing two heavy industrial gunmetal steel foot pedals side-by-side in front view: left wider ribbed brake pedal, right taller slotted gas accelerator pedal, both framed with beveled dark titanium plates, corner bolts, and glowing burnt-orange accent lines, crisp metallic game UI art style, isolated on solid dark #0F172A background, no text.
```

### 5.2 دکمه‌های چرخش چپ/راست و توقف/شروع مجدد (`img_ui_buttons`)
```text
2D game UI asset sheet showing four tactical sci-fi metallic buttons: two circular riveted gunmetal buttons with glowing amber curved rotate-left and rotate-right arrows, and two chamfered square gunmetal buttons with glowing amber restart-arrow and pause-bars icons, dark steel bevels with orange rim highlights, crisp mobile racing HUD style, isolated on solid dark #0F172A background, no text.
```

### 5.3 کیلومترشمار دایره‌ای (`img_ui_speedometer`)
```text
2D game HUD speedometer gauge frame, circular riveted dark gunmetal steel arch open at the bottom, segmented glowing orange-amber speed tick marks around the inner arc, subtle cyan highlight glow, futuristic off-road trials UI design, isolated on solid dark #0F172A background, no numbers, no text.
```
