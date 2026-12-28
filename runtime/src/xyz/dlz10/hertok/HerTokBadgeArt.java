/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

/**
 * Curated 24-badge Google Material You 3 Expressive vector renderer for HerTok.
 * Unified tonal-pastel containers (M3 seal8, superellipse squircle, circle), subtle
 * tonal rim contrast, and crisp Material/expressive duotone glyphs.
 */
public final class HerTokBadgeArt {

    // Clean analytically smooth 8-lobe Material 3 Expressive Cookie/Seal (matches v4 preview)
    private static final String SEAL8_512 =
        "M256.00,10.00 C288.20,10.00 310.97,51.47 336.36,61.99 C361.76,72.50 407.18,59.28 429.95,82.05 " +
        "C452.72,104.82 439.50,150.24 450.01,175.64 C460.53,201.03 502.00,223.80 502.00,256.00 " +
        "C502.00,288.20 460.53,310.97 450.01,336.36 C439.50,361.76 452.72,407.18 429.95,429.95 " +
        "C407.18,452.72 361.76,439.50 336.36,450.01 C310.97,460.53 288.20,502.00 256.00,502.00 " +
        "C223.80,502.00 201.03,460.53 175.64,450.01 C150.24,439.50 104.82,452.72 82.05,429.95 " +
        "C59.28,407.18 72.50,361.76 61.99,336.36 C51.47,310.97 10.00,288.20 10.00,256.00 " +
        "C10.00,223.80 51.47,201.03 61.99,175.64 C72.50,150.24 59.28,104.82 82.05,82.05 " +
        "C104.82,59.28 150.24,72.50 175.64,61.99 C201.03,51.47 223.80,10.00 256.00,10.00 Z";

    private static final String SQUIRCLE_512 =
        "M256.00,20.00 C271.64,20.00 286.73,19.84 302.93,20.06 C319.13,20.29 335.76,19.83 353.19,21.37 " +
        "C370.61,22.90 390.33,23.54 407.48,29.30 C424.63,35.05 443.56,43.37 456.10,55.90 " +
        "C468.63,68.44 476.95,87.37 482.70,104.52 C488.46,121.67 489.10,141.39 490.63,158.81 " +
        "C492.17,176.24 491.71,192.87 491.94,209.07 C492.16,225.27 492.00,240.36 492.00,256.00 " +
        "C492.00,271.64 492.16,286.73 491.94,302.93 C491.71,319.13 492.17,335.76 490.63,353.19 " +
        "C489.10,370.61 488.46,390.33 482.70,407.48 C476.95,424.63 468.63,443.56 456.10,456.10 " +
        "C443.56,468.63 424.63,476.95 407.48,482.70 C390.33,488.46 370.61,489.10 353.19,490.63 " +
        "C335.76,492.17 319.13,491.71 302.93,491.94 C286.73,492.16 271.64,492.00 256.00,492.00 " +
        "C240.36,492.00 225.27,492.16 209.07,491.94 C192.87,491.71 176.24,492.17 158.81,490.63 " +
        "C141.39,489.10 121.67,488.46 104.52,482.70 C87.37,476.95 68.44,468.63 55.90,456.10 " +
        "C43.37,443.56 35.05,424.63 29.30,407.48 C23.54,390.33 22.90,370.61 21.37,353.19 " +
        "C19.83,335.76 20.29,319.13 20.06,302.93 C19.84,286.73 20.00,271.64 20.00,256.00 " +
        "C20.00,240.36 19.84,225.27 20.06,209.07 C20.29,192.87 19.83,176.24 21.37,158.81 " +
        "C22.90,141.39 23.54,121.67 29.30,104.52 C35.05,87.37 43.37,68.44 55.90,55.90 " +
        "C68.44,43.37 87.37,35.05 104.52,29.30 C121.67,23.54 141.39,22.90 158.81,21.37 " +
        "C176.24,19.83 192.87,20.29 209.07,20.06 C225.27,19.84 240.36,20.00 256.00,20.00 Z";

    private static final class BadgeSpec {
        final int idx;
        final String code, title, container, bgHex, fgHex, accentHex, d, accentD;
        final float vw, scaleMul, cxOpt, cyOpt;
        final boolean evenOdd, accentUnder;

        BadgeSpec(int idx, String code, String title, String container,
                  String bgHex, String fgHex, String accentHex,
                  float vw, String d, boolean evenOdd, String accentD, boolean accentUnder,
                  float scaleMul, float cxOpt, float cyOpt) {
            this.idx = idx;
            this.code = code;
            this.title = title;
            this.container = container;
            this.bgHex = bgHex;
            this.fgHex = fgHex;
            this.accentHex = accentHex;
            this.vw = vw;
            this.d = d;
            this.evenOdd = evenOdd;
            this.accentD = accentD;
            this.accentUnder = accentUnder;
            this.scaleMul = scaleMul;
            this.cxOpt = cxOpt;
            this.cyOpt = cyOpt;
        }
    }

    private static final BadgeSpec[] SPECS = {
        new BadgeSpec(0, "owner", HerLang.tr("Создатель", "Owner"), "seal8", "#FFE08A", "#452A00", "#8A5600", 256.0f,
            "M50 184 H206 A10 10 0 0 1 206 204 H50 A10 10 0 0 1 50 184 Z " +
            "M46 164 L29 88 C23 82 24 70 33 64 C42 59 53 65 54 75 L88 108 " +
            "L117 58 C113 51 117 40 128 40 C139 40 143 51 139 58 L168 108 " +
            "L202 75 C203 65 214 59 223 64 C232 70 233 82 227 88 L210 164 Z",
            false, null, false, 0.56f, 128.0f, 122.0f),

        new BadgeSpec(1, "verified", HerLang.tr("Верификация", "Verified"), "seal8", "#0095F6", "#FFFFFF", "#BBE6FF", 24.0f,
            "M9.4 17.55a1.25 1.25 0 0 1-.89-.37L4.4 13.07a1.25 1.25 0 1 1 1.77-1.77l3.23 3.23 " +
            "8.43-8.43a1.25 1.25 0 1 1 1.77 1.77l-9.31 9.31a1.25 1.25 0 0 1-.89.37z",
            false, null, false, 0.56f, 12.0f, 11.7f),

        new BadgeSpec(2, "hertok", "HerTok", "squircle", "#4D2F8B", "#F3ECFF", "#C8B3FF", 512.0f,
            "M292 114 C308 152 340 179 384 188 L384 248 C343 243 312 228 292 206 " +
            "L292 324 C292 378 249 418 197 418 C145 418 106 378 106 326 " +
            "C106 274 145 234 197 234 C209 234 221 237 232 242 L232 302 " +
            "C222 295 210 292 199 292 C179 292 164 307 164 326 C164 345 179 360 199 360 " +
            "C221 360 236 345 236 322 L236 114 Z",
            false,
            "M278 118 C294 156 326 183 370 192 L370 252 C329 247 298 232 278 210 " +
            "L278 328 C278 382 235 422 183 422 C131 422 92 382 92 330 " +
            "C92 278 131 238 183 238 C195 238 207 241 218 246 L218 306 " +
            "C208 299 196 296 185 296 C165 296 150 311 150 330 C150 349 165 364 185 364 " +
            "C207 364 222 349 222 326 L222 118 Z",
            true, 0.56f, 244.0f, 266.0f),

        new BadgeSpec(3, "friend", HerLang.tr("Друг", "Friend"), "circle", "#FFE2B8", "#4D2800", "#A65B00", 24.0f,
            "M1 17.2q0-.85.438-1.562T2.6 14.55q1.55-.775 3.15-1.162T9 13t3.25.388t3.15 1.162q.725.375 1.163 1.088T17 17.2v.8q0 .825-.587 1.413T15 20H3q-.825 0-1.412-.587T1 18z" +
            "M18.45 20q.275-.45.413-.962T19 18v-1q0-1.1-.612-2.113T16.65 13.15q1.275.15 2.4.513t2.1.887q.9.5 1.375 1.112T23 17v1q0 .825-.587 1.413T21 20z" +
            "M6.175 10.825Q5 9.65 5 8t1.175-2.825T9 4t2.825 1.175T13 8t-1.175 2.825T9 12t-2.825-1.175" +
            "m11.65 0Q16.65 12 15 12q-.275 0-.7-.062t-.7-.138q.675-.8 1.038-1.775T15 8t-.362-2.025T13.6 4.2q.35-.125.7-.163T15 4q1.65 0 2.825 1.175T19 8t-1.175 2.825",
            false, null, false, 0.57f, 12.0f, 12.0f),

        new BadgeSpec(4, "vip", "VIP", "seal8", "#EADDFF", "#381E72", "#7C4DFF", 256.0f,
            "M68 54 L188 54 C194 54 199 57 203 62 L232 102 C236 108 235 116 230 121 L136 212 " +
            "C131 217 125 217 120 212 L26 121 C21 116 20 108 24 102 L53 62 C57 57 62 54 68 54 Z " +
            "M38 104 H218 V116 H38 Z " +
            "M90 54 L104 54 L86 106 L72 106 Z " +
            "M152 54 L166 54 L184 106 L170 106 Z " +
            "M74 114 L88 114 L126 196 L114 196 Z " +
            "M168 114 L182 114 L142 196 L130 196 Z",
            true, null, false, 0.56f, 128.0f, 134.0f),

        new BadgeSpec(5, "supporter", HerLang.tr("Саппортер", "Supporter"), "seal8", "#FFD8E4", "#5F1133", "#AD1457", 24.0f,
            "M7 20.025V11h1.6q.175 0 .35.038t.35.087l6.925 2.575q.35.125.563.45t.212.675q0 .525-.363.85T15.8 16h-2.625q-.125 0-.187-.012t-.163-.063l-1.6-.625l-.325.975l1.925.675q.05.025.15.038t.175.012H20q.8 0 1.4.575T22 19l-7.975 3z" +
            "M1 22V11h4v11zm15-9l-4.15-4.05q-.775-.75-1.312-1.662T10 5.3q0-1.375.963-2.337T13.3 2q.8 0 1.5.338t1.2.912q.5-.575 1.2-.913T18.7 2q1.375 0 2.338.963T22 5.3q0 1.075-.525 1.988t-1.3 1.662z",
            false, null, false, 0.55f, 11.8f, 12.2f),

        new BadgeSpec(6, "dev", HerLang.tr("Разработчик", "Developer"), "squircle", "#B8F1C4", "#063B19", "#187A3A", 256.0f,
            "M76 80 L28 128 L76 176 A14 14 0 0 0 96 156 L68 128 L96 100 A14 14 0 0 0 76 80 Z " +
            "M180 80 A14 14 0 0 0 160 100 L188 128 L160 156 A14 14 0 0 0 180 176 L228 128 Z " +
            "M144 58 A12 12 0 0 0 132 66 L102 186 A12 12 0 0 0 125 192 L155 72 A12 12 0 0 0 144 58 Z",
            false, null, false, 0.62f, 128.0f, 128.0f),

        new BadgeSpec(7, "hermax", "HerMax", "squircle", "#4D2F8B", "#F3ECFF", "#D0BCFF", 256.0f,
            "M128 34 L144 58 L128 82 L112 58 Z " +
            "M38 198 V88 C38 72 56 64 68 75 L128 130 L188 75 C200 64 218 72 218 88 V198 " +
            "A16 16 0 0 1 186 198 V126 L139 170 C133 176 123 176 117 170 L70 126 V198 " +
            "A16 16 0 0 1 38 198 Z",
            false, "M128 34 L144 58 L128 82 L112 58 Z", false, 0.58f, 128.0f, 124.0f),

        new BadgeSpec(8, "moderator", HerLang.tr("Модератор", "Moderator"), "seal8", "#C2E7FF", "#003B5C", "#00669E", 256.0f,
            "M208 40H48a16 16 0 0 0-16 16v56c0 52.72 25.52 84.67 46.93 102.19c23.06 18.86 46 25.26 47 25.53" +
            "a8 8 0 0 0 4.2 0c1-.27 23.91-6.67 47-25.53C198.48 196.67 224 164.72 224 112V56a16 16 0 0 0-16-16" +
            "m-32 69l-58 58a10 10 0 0 1-14.14 0l-26-26a10 10 0 0 1 14.14-14.14L111 146l51-51a10 10 0 0 1 14 14Z",
            false, null, false, 0.55f, 128.0f, 128.0f),

        new BadgeSpec(9, "fire", HerLang.tr("Огонёк", "Streak"), "circle", "#FFDBD1", "#7D1A00", "#D93814", 256.0f,
            "M173.79 51.48a221.3 221.3 0 0 0-41.67-34.34a8 8 0 0 0-8.24 0a221.3 221.3 0 0 0-41.67 34.34" +
            "C54.59 80.48 40 112.47 40 144a88 88 0 0 0 176 0c0-31.53-14.59-63.52-42.21-92.52" +
            "M96 184c0-27.67 22.53-47.28 32-54.3c9.48 7 32 26.63 32 54.3a32 32 0 0 1-64 0",
            true,
            "M96 184c0-27.67 22.53-47.28 32-54.3c9.48 7 32 26.63 32 54.3a32 32 0 0 1-64 0",
            false, 0.56f, 128.0f, 124.0f),

        new BadgeSpec(10, "kitty", HerLang.tr("Китик", "Kitty"), "circle", "#D0BCFF", "#2A1459", "#6750A4", 24.0f,
            "M4.5 12.125q-1.05 0-1.775-.725T2 9.625t.725-1.775T4.5 7.125t1.775.725T7 9.625T6.275 11.4t-1.775.725" +
            "M7.225 7.4Q6.5 6.675 6.5 5.625t.725-1.775T9 3.125t1.775.725t.725 1.775t-.725 1.775T9 8.125T7.225 7.4" +
            "m6 0q-.725-.725-.725-1.775t.725-1.775T15 3.125t1.775.725t.725 1.775t-.725 1.775T15 8.125T13.225 7.4" +
            "m6.275 4.725q-1.05 0-1.775-.725T17 9.625t.725-1.775t1.775-.725t1.775.725T22 9.625t-.725 1.775t-1.775.725" +
            "m-12.85 10q-1.125 0-1.888-.862T4 19.225q0-1.3.888-2.275t1.762-1.925q.725-.775 1.25-1.687t1.25-1.713" +
            "q.55-.65 1.275-1.075T12 10.125t1.575.4t1.275 1.05q.7.8 1.238 1.725t1.262 1.725q.875.95 1.762 1.925" +
            "T20 19.225q0 1.175-.763 2.038t-1.887.862q-1.35 0-2.675-.225T12 21.675t-2.675.225t-2.675.225",
            false, null, false, 0.56f, 12.0f, 12.6f),

        new BadgeSpec(11, "heart", HerLang.tr("Любимчик", "Sweetheart"), "circle", "#FFD8E4", "#8C1D40", "#D81B60", 256.0f,
            "M240 102c0 70-103.79 126.66-108.21 129a8 8 0 0 1-7.58 0C119.79 228.66 16 172 16 102" +
            "a62.07 62.07 0 0 1 62-62c20.65 0 38.73 8.88 50 23.89C139.27 48.88 157.35 40 178 40" +
            "a62.07 62.07 0 0 1 62 62",
            false, null, false, 0.52f, 128.0f, 135.0f),

        new BadgeSpec(12, "music", HerLang.tr("Меломан", "Music Lover"), "circle", "#B8F3D8", "#003824", "#008256", 256.0f,
            "M212.92 17.71a7.89 7.89 0 0 0-6.86-1.46l-128 32A8 8 0 0 0 72 56v110.1" +
            "A36 36 0 1 0 88 196v-93.75l112-28v59.85a36 36 0 1 0 16 29.9V24a8 8 0 0 0-3.08-6.29",
            false, null, false, 0.56f, 120.0f, 124.0f),

        new BadgeSpec(13, "star", HerLang.tr("Звезда", "Star"), "seal8", "#EADDFF", "#381E72", "#6750A4", 256.0f,
            "M108 32 C116 86 146 116 200 124 C146 132 116 162 108 216 " +
            "C100 162 70 132 16 124 C70 116 100 86 108 32 Z " +
            "M194 148 C198 170 212 184 234 188 C212 192 198 206 194 228 " +
            "C190 206 176 192 154 188 C176 184 190 170 194 148 Z",
            false, null, false, 0.56f, 124.0f, 128.0f),

        new BadgeSpec(14, "ghost", HerLang.tr("Призрак", "Ghost"), "circle", "#DDE3EE", "#1D283A", "#4A5A75", 256.0f,
            "M128 24a96.11 96.11 0 0 0-96 96v96a8 8 0 0 0 13.07 6.19l24.26-19.85l24.27 19.85" +
            "a8 8 0 0 0 10.13 0L128 202.34l24.27 19.85a8 8 0 0 0 10.13 0l24.27-19.85l24.26 19.85" +
            "A8 8 0 0 0 224 216v-96a96.11 96.11 0 0 0-96-96m-30 108a15 15 0 1 1 15-15a15 15 0 0 1-15 15" +
            "m60 0a15 15 0 1 1 15-15a15 15 0 0 1-15 15",
            false, null, false, 0.55f, 128.0f, 126.0f),

        new BadgeSpec(15, "legend", HerLang.tr("Легенда", "Legend"), "seal8", "#FFE08A", "#4D2600", "#9E5600", 256.0f,
            "M228 60H202V48a10 10 0 0 0-10-10H64a10 10 0 0 0-10 10v12H28A16 16 0 0 0 12 76v18" +
            "a42 42 0 0 0 42 42h6A78 78 0 0 0 116 190V212H92a10 10 0 0 0 0 20h72a10 10 0 0 0 0-20h-24v-22" +
            "a78 78 0 0 0 56-54h6a42 42 0 0 0 42-42V76a16 16 0 0 0-16-16M54 114a22 22 0 0 1-22-22V80h22v26" +
            "q0 4 .4 8ZM224 92a22 22 0 0 1-22 22h-.4q.4-4 .4-8V80h22Z",
            false, null, false, 0.56f, 128.0f, 134.0f),

        new BadgeSpec(16, "poop", HerLang.tr("Какашка", "Poop"), "circle", "#EFE0D2", "#5C3317", "#8B542E", 256.0f,
            "M54 172 H202 C217 172 228 183 228 197 C228 211 217 222 202 222 H54 " +
            "C39 222 28 211 28 197 C28 183 39 172 54 172 Z " +
            "M70 112 H186 C199 112 210 123 210 137 C210 151 199 162 186 162 H70 " +
            "C57 162 46 151 46 137 C46 123 57 112 70 112 Z " +
            "M94 68 C94 50 112 32 128 20 C146 34 144 52 158 66 C172 66 184 76 184 89 " +
            "C184 98 176 102 166 102 H90 C78 102 68 94 68 83 C68 72 78 66 94 68 Z " +
            "M84 136 A10 11 0 1 0 104 136 A10 11 0 1 0 84 136 Z " +
            "M152 136 A10 11 0 1 0 172 136 A10 11 0 1 0 152 136 Z " +
            "M108 186 Q128 202 148 186 Q128 194 108 186 Z",
            true, null, false, 0.60f, 128.0f, 128.0f),

        new BadgeSpec(17, "clown", HerLang.tr("Клоун", "Clown"), "circle", "#FFD8E4", "#5F1133", "#E11D48", 256.0f,
            "M48 76 C28 84 22 108 32 126 C26 142 36 164 56 166 C68 202 96 222 128 222 " +
            "C160 222 188 202 200 166 C220 164 230 142 224 126 C234 108 228 84 208 76 " +
            "C196 50 164 36 128 36 C92 36 60 50 48 76 Z " +
            "M78 112 A12 15 0 1 0 102 112 A12 15 0 1 0 78 112 Z " +
            "M154 112 A12 15 0 1 0 178 112 A12 15 0 1 0 154 112 Z " +
            "M82 164 C96 192 160 192 174 164 C158 176 98 176 82 164 Z " +
            "M106 140 A22 22 0 1 1 150 140 A22 22 0 1 1 106 140 Z",
            true, "M106 140 A22 22 0 1 0 150 140 A22 22 0 1 0 106 140 Z", false, 0.58f, 128.0f, 128.0f),

        new BadgeSpec(18, "skull", HerLang.tr("Череп", "Skull"), "circle", "#DDE3EE", "#1C2536", "#546582", 256.0f,
            "M128 28 C74 28 36 68 36 118 C36 148 50 172 72 186 V210 C72 220 80 228 90 228 " +
            "H102 V204 H116 V228 H140 V204 H154 V228 H166 C176 228 184 220 184 210 V186 " +
            "C206 172 220 148 220 118 C220 68 182 28 128 28 Z " +
            "M68 128 A22 24 0 1 0 112 128 A22 24 0 1 0 68 128 Z " +
            "M144 128 A22 24 0 1 0 188 128 A22 24 0 1 0 144 128 Z " +
            "M128 152 L114 176 H142 Z",
            true, null, false, 0.57f, 128.0f, 128.0f),

        new BadgeSpec(19, "toxic", HerLang.tr("Токсик", "Toxic"), "squircle", "#D4F7A8", "#193800", "#3F7A00", 256.0f,
            "M82.0 82.0 A46.0 46.0 0 1 0 174.0 82.0 A46.0 46.0 0 1 0 82.0 82.0 Z " +
            "M96.0 68.0 A32.0 32.0 0 1 1 160.0 68.0 A32.0 32.0 0 1 1 96.0 68.0 Z " +
            "M127.0 160.0 A46.0 46.0 0 1 0 219.0 160.0 A46.0 46.0 0 1 0 127.0 160.0 Z " +
            "M153.2 167.0 A32.0 32.0 0 1 1 217.2 167.0 A32.0 32.0 0 1 1 153.2 167.0 Z " +
            "M37.0 160.0 A46.0 46.0 0 1 0 129.0 160.0 A46.0 46.0 0 1 0 37.0 160.0 Z " +
            "M38.8 167.0 A32.0 32.0 0 1 1 102.8 167.0 A32.0 32.0 0 1 1 38.8 167.0 Z " +
            "M106.0 134.0 A22 22 0 1 1 150.0 134.0 A22 22 0 1 1 106.0 134.0 Z " +
            "M117.0 134.0 A11 11 0 1 0 139.0 134.0 A11 11 0 1 0 117.0 134.0 Z",
            true, null, false, 0.62f, 128.0f, 124.0f),

        new BadgeSpec(20, "bot", HerLang.tr("Бот", "Bot"), "squircle", "#D6E2FF", "#102B6B", "#2F58B8", 256.0f,
            "M128 20 A14 14 0 0 1 142 34 C142 40 138 45 135 47 V62 H178 A28 28 0 0 1 206 90 " +
            "V108 H216 A14 14 0 0 1 216 136 H206 V176 A28 28 0 0 1 178 204 H78 " +
            "A28 28 0 0 1 50 176 V136 H40 A14 14 0 0 1 40 108 H50 V90 " +
            "A28 28 0 0 1 78 62 H121 V47 C118 45 114 40 114 34 A14 14 0 0 1 128 20 Z " +
            "M80 120 A16 16 0 1 0 112 120 A16 16 0 1 0 80 120 Z " +
            "M144 120 A16 16 0 1 0 176 120 A16 16 0 1 0 144 120 Z " +
            "M96 162 H160 A8 8 0 0 1 160 178 H96 A8 8 0 0 1 96 162 Z",
            true, null, false, 0.60f, 128.0f, 114.0f),

        new BadgeSpec(21, "boom", HerLang.tr("Бомба", "Bomb"), "circle", "#FFE0C2", "#4D1600", "#E53935", 256.0f,
            "M36 142 A70 70 0 1 0 176 142 A70 70 0 1 0 36 142 Z " +
            "M138 66 L160 44 L182 66 L160 88 Z " +
            "M164 56 C178 40 194 36 212 42 A7 7 0 0 1 208 55 C195 51 184 55 174 66 Z",
            false,
            "M214 14 L220 34 L240 40 L220 46 L214 66 L208 46 L188 40 L208 34 Z",
            false, 0.58f, 128.0f, 122.0f),

        new BadgeSpec(22, "devil", HerLang.tr("Демон", "Devil"), "seal8", "#FFDAD6", "#7A0010", "#BA1A1A", 256.0f,
            "M38 36 C52 62 68 74 92 78 C110 66 146 66 164 78 C188 74 204 62 218 36 " +
            "C228 72 222 108 198 126 C198 152 184 182 158 202 C142 214 133 220 128 220 " +
            "C123 220 114 214 98 202 C72 182 58 152 58 126 C34 108 28 72 38 36 Z " +
            "M70 124 L112 146 C104 164 76 156 70 124 Z " +
            "M186 124 L144 146 C152 164 180 156 186 124 Z",
            true, null, false, 0.56f, 128.0f, 128.0f),

        new BadgeSpec(23, "lightning", HerLang.tr("Молния", "Lightning"), "circle", "#FFF0A6", "#4A3400", "#A67700", 256.0f,
            "m213.85 125.46l-112 120a8 8 0 0 1-13.69-7l14.66-73.33l-57.63-21.64a8 8 0 0 1-3-13l112-120" +
            "a8 8 0 0 1 13.69 7l-14.7 73.41l57.63 21.61a8 8 0 0 1 3 12.95Z",
            false, null, false, 0.57f, 128.0f, 128.0f)
    };

    private static Path sSeal8Path;
    private static Path sSquirclePath;
    private static final Path[] sGlyphCache = new Path[SPECS.length];
    private static final Path[] sAccentCache = new Path[SPECS.length];

    private HerTokBadgeArt() {}

    public static String defaultColorHex(int idx) {
        int safe = Math.max(0, Math.min(SPECS.length - 1, idx));
        return SPECS[safe].bgHex;
    }

    private static synchronized Path getSeal8Path() {
        if (sSeal8Path == null) {
            sSeal8Path = parseSvg(SEAL8_512, false);
        }
        return sSeal8Path;
    }

    private static synchronized Path getSquirclePath() {
        if (sSquirclePath == null) {
            sSquirclePath = parseSvg(SQUIRCLE_512, false);
        }
        return sSquirclePath;
    }

    private static synchronized Path getGlyphPath(int idx) {
        BadgeSpec sp = SPECS[idx];
        if (sGlyphCache[idx] == null) {
            sGlyphCache[idx] = parseSvg(sp.d, sp.evenOdd);
        }
        return sGlyphCache[idx];
    }

    private static synchronized Path getAccentPath(int idx) {
        BadgeSpec sp = SPECS[idx];
        if (sp.accentD == null) return null;
        if (sAccentCache[idx] == null) {
            sAccentCache[idx] = parseSvg(sp.accentD, false);
        }
        return sAccentCache[idx];
    }

    public static Drawable createDrawable(int idx, String customHex, int size, int leftGap) {
        return new M3BadgeDrawable(idx, customHex, size, leftGap);
    }

    public static class M3BadgeDrawable extends Drawable {
        private final int idx;
        private final int bgColor;
        private final int fgColor;
        private final int accentColor;
        private final int rimColor;
        private final int size;
        private final int leftGap;
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint accentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path workContainer = new Path();
        private final Path workGlyph = new Path();
        private final Path workAccent = new Path();
        private final Matrix workMx = new Matrix();

        public M3BadgeDrawable(int idx, String customHex, int size, int leftGap) {
            this.idx = Math.max(0, Math.min(SPECS.length - 1, idx));
            this.size = Math.max(1, size);
            this.leftGap = Math.max(0, leftGap);
            BadgeSpec sp = SPECS[this.idx];
            int defBg = Color.parseColor(sp.bgHex);
            int defFg = Color.parseColor(sp.fgHex);
            int defAcc = Color.parseColor(sp.accentHex);
            int resolvedBg = parseColorSafe(customHex, defBg);
            boolean overridden = customHex != null && !customHex.trim().isEmpty() && resolvedBg != defBg;
            this.bgColor = resolvedBg;
            this.fgColor = overridden ? contrastInk(resolvedBg) : defFg;
            this.accentColor = overridden ? this.fgColor : defAcc;
            this.rimColor = Color.argb(42, Color.red(this.fgColor), Color.green(this.fgColor), Color.blue(this.fgColor));

            bgPaint.setStyle(Paint.Style.FILL);
            bgPaint.setColor(this.bgColor);
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setColor(this.rimColor);
            rimPaint.setStrokeWidth(Math.max(1f, this.size * (10f / 512f)));
            fgPaint.setStyle(Paint.Style.FILL);
            fgPaint.setColor(this.fgColor);
            accentPaint.setStyle(Paint.Style.FILL);
            accentPaint.setColor(this.accentColor);
        }

        @Override
        public int getIntrinsicWidth() {
            return size + leftGap;
        }

        @Override
        public int getIntrinsicHeight() {
            return size;
        }

        @Override
        public void draw(Canvas canvas) {
            float x0 = getBounds().left + leftGap;
            float y0 = getBounds().top;
            float s = size;
            BadgeSpec sp = SPECS[idx];

            if ("seal8".equals(sp.container) || "squircle".equals(sp.container)) {
                workMx.reset();
                workMx.postScale(s / 512f, s / 512f);
                workMx.postTranslate(x0, y0);
                workContainer.set("seal8".equals(sp.container) ? getSeal8Path() : getSquirclePath());
                workContainer.transform(workMx);
                canvas.drawPath(workContainer, bgPaint);
                canvas.save();
                canvas.clipPath(workContainer);
                canvas.drawPath(workContainer, rimPaint);
                canvas.restore();
            } else {
                float rFill = s * (236f / 512f);
                float rRim = s * (231f / 512f);
                float cx = x0 + s * 0.5f;
                float cy = y0 + s * 0.5f;
                canvas.drawCircle(cx, cy, rFill, bgPaint);
                canvas.drawCircle(cx, cy, rRim, rimPaint);
            }

            float scale = (s * sp.scaleMul) / sp.vw;
            workMx.reset();
            workMx.postTranslate(-sp.cxOpt, -sp.cyOpt);
            workMx.postScale(scale, scale);
            workMx.postTranslate(x0 + s * 0.5f, y0 + s * 0.5f);

            Path rawAccent = getAccentPath(idx);
            if (rawAccent != null && sp.accentUnder) {
                workAccent.set(rawAccent);
                workAccent.transform(workMx);
                canvas.drawPath(workAccent, accentPaint);
            }

            workGlyph.set(getGlyphPath(idx));
            workGlyph.transform(workMx);
            canvas.drawPath(workGlyph, fgPaint);

            if (rawAccent != null && !sp.accentUnder) {
                workAccent.set(rawAccent);
                workAccent.transform(workMx);
                canvas.drawPath(workAccent, accentPaint);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            bgPaint.setAlpha(alpha);
            rimPaint.setAlpha(Math.round(alpha * (42f / 255f)));
            fgPaint.setAlpha(alpha);
            accentPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            bgPaint.setColorFilter(colorFilter);
            fgPaint.setColorFilter(colorFilter);
            accentPaint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static int contrastInk(int bg) {
        double lum = 0.299 * Color.red(bg) + 0.587 * Color.green(bg) + 0.114 * Color.blue(bg);
        return lum > 152.0 ? 0xFF211F26 : Color.WHITE;
    }

    private static int parseColorSafe(String hex, int fallback) {
        if (hex == null || hex.trim().isEmpty()) return fallback;
        try {
            String clean = hex.trim();
            if (!clean.startsWith("#")) clean = "#" + clean;
            return Color.parseColor(clean);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static Path parseSvg(String d, boolean evenOdd) {
        Path path = new Path();
        path.setFillType(evenOdd ? Path.FillType.EVEN_ODD : Path.FillType.WINDING);
        int len = d.length();
        int[] idx = {0};
        float curX = 0f, curY = 0f, startX = 0f, startY = 0f, lastCtrlX = 0f, lastCtrlY = 0f;
        char cmd = 0, prevCmd = 0;
        while (idx[0] < len) {
            skip(d, idx);
            if (idx[0] >= len) break;
            char c = d.charAt(idx[0]);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) {
                cmd = c;
                idx[0]++;
            } else if (cmd == 0) {
                idx[0]++;
                continue;
            }
            switch (cmd) {
                case 'Z': case 'z':
                    path.close();
                    curX = startX; curY = startY;
                    prevCmd = cmd; cmd = 0;
                    break;
                case 'M': case 'm': {
                    float x = nextFloat(d, idx), y = nextFloat(d, idx);
                    if (cmd == 'm') { x += curX; y += curY; }
                    path.moveTo(x, y);
                    curX = x; curY = y; startX = x; startY = y;
                    prevCmd = cmd; cmd = (cmd == 'm') ? 'l' : 'L';
                    break;
                }
                case 'L': case 'l': {
                    float x = nextFloat(d, idx), y = nextFloat(d, idx);
                    if (cmd == 'l') { x += curX; y += curY; }
                    path.lineTo(x, y);
                    curX = x; curY = y; prevCmd = cmd;
                    break;
                }
                case 'H': case 'h': {
                    float x = nextFloat(d, idx);
                    if (cmd == 'h') x += curX;
                    path.lineTo(x, curY);
                    curX = x; prevCmd = cmd;
                    break;
                }
                case 'V': case 'v': {
                    float y = nextFloat(d, idx);
                    if (cmd == 'v') y += curY;
                    path.lineTo(curX, y);
                    curY = y; prevCmd = cmd;
                    break;
                }
                case 'C': case 'c': {
                    float x1 = nextFloat(d, idx), y1 = nextFloat(d, idx);
                    float x2 = nextFloat(d, idx), y2 = nextFloat(d, idx);
                    float x = nextFloat(d, idx), y = nextFloat(d, idx);
                    if (cmd == 'c') { x1 += curX; y1 += curY; x2 += curX; y2 += curY; x += curX; y += curY; }
                    path.cubicTo(x1, y1, x2, y2, x, y);
                    lastCtrlX = x2; lastCtrlY = y2; curX = x; curY = y; prevCmd = cmd;
                    break;
                }
                case 'S': case 's': {
                    float x1 = curX, y1 = curY;
                    if (prevCmd == 'C' || prevCmd == 'c' || prevCmd == 'S' || prevCmd == 's') {
                        x1 = 2f * curX - lastCtrlX; y1 = 2f * curY - lastCtrlY;
                    }
                    float x2 = nextFloat(d, idx), y2 = nextFloat(d, idx);
                    float x = nextFloat(d, idx), y = nextFloat(d, idx);
                    if (cmd == 's') { x2 += curX; y2 += curY; x += curX; y += curY; }
                    path.cubicTo(x1, y1, x2, y2, x, y);
                    lastCtrlX = x2; lastCtrlY = y2; curX = x; curY = y; prevCmd = cmd;
                    break;
                }
                case 'Q': case 'q': {
                    float x1 = nextFloat(d, idx), y1 = nextFloat(d, idx);
                    float x = nextFloat(d, idx), y = nextFloat(d, idx);
                    if (cmd == 'q') { x1 += curX; y1 += curY; x += curX; y += curY; }
                    path.quadTo(x1, y1, x, y);
                    lastCtrlX = x1; lastCtrlY = y1; curX = x; curY = y; prevCmd = cmd;
                    break;
                }
                case 'T': case 't': {
                    float x1 = curX, y1 = curY;
                    if (prevCmd == 'Q' || prevCmd == 'q' || prevCmd == 'T' || prevCmd == 't') {
                        x1 = 2f * curX - lastCtrlX; y1 = 2f * curY - lastCtrlY;
                    }
                    float x = nextFloat(d, idx), y = nextFloat(d, idx);
                    if (cmd == 't') { x += curX; y += curY; }
                    path.quadTo(x1, y1, x, y);
                    lastCtrlX = x1; lastCtrlY = y1; curX = x; curY = y; prevCmd = cmd;
                    break;
                }
                case 'A': case 'a': {
                    float rx = nextFloat(d, idx), ry = nextFloat(d, idx);
                    float rot = nextFloat(d, idx);
                    boolean large = nextFlag(d, idx), sweep = nextFlag(d, idx);
                    float x = nextFloat(d, idx), y = nextFloat(d, idx);
                    if (cmd == 'a') { x += curX; y += curY; }
                    arcTo(path, curX, curY, x, y, rx, ry, rot, large, sweep);
                    curX = x; curY = y; lastCtrlX = x; lastCtrlY = y; prevCmd = cmd;
                    break;
                }
                default: idx[0]++; break;
            }
        }
        return path;
    }

    private static void skip(String d, int[] idx) {
        while (idx[0] < d.length()) {
            char c = d.charAt(idx[0]);
            if (c == ' ' || c == '\t' || c == '\r' || c == '\n' || c == ',') idx[0]++;
            else break;
        }
    }

    private static boolean nextFlag(String d, int[] idx) {
        skip(d, idx);
        return idx[0] < d.length() && d.charAt(idx[0]++) == '1';
    }

    private static float nextFloat(String d, int[] idx) {
        skip(d, idx);
        int start = idx[0], n = d.length();
        boolean dot = false, exp = false;
        if (idx[0] < n && (d.charAt(idx[0]) == '-' || d.charAt(idx[0]) == '+')) idx[0]++;
        while (idx[0] < n) {
            char c = d.charAt(idx[0]);
            if (c >= '0' && c <= '9') idx[0]++;
            else if (c == '.' && !dot && !exp) { dot = true; idx[0]++; }
            else if ((c == 'e' || c == 'E') && !exp) {
                exp = true; idx[0]++;
                if (idx[0] < n && (d.charAt(idx[0]) == '-' || d.charAt(idx[0]) == '+')) idx[0]++;
            } else break;
        }
        if (idx[0] == start) return 0f;
        try { return Float.parseFloat(d.substring(start, idx[0])); } catch (Throwable t) { return 0f; }
    }

    private static void arcTo(Path p, double x0, double y0, double x1, double y1,
                              double a, double b, double thetaDeg, boolean largeArc, boolean sweep) {
        if (x0 == x1 && y0 == y1) return;
        if (a == 0 || b == 0) { p.lineTo((float) x1, (float) y1); return; }
        double theta = Math.toRadians(thetaDeg);
        double cosT = Math.cos(theta), sinT = Math.sin(theta);
        double dx = (x0 - x1) / 2.0, dy = (y0 - y1) / 2.0;
        double x0p = cosT * dx + sinT * dy, y0p = -sinT * dx + cosT * dy;
        a = Math.abs(a); b = Math.abs(b);
        double lambda = (x0p * x0p) / (a * a) + (y0p * y0p) / (b * b);
        if (lambda > 1.0) { double sq = Math.sqrt(lambda); a *= sq; b *= sq; }
        double rx2 = a * a, ry2 = b * b, x0p2 = x0p * x0p, y0p2 = y0p * y0p;
        double num = Math.max(0.0, rx2 * ry2 - rx2 * y0p2 - ry2 * x0p2);
        double den = rx2 * y0p2 + ry2 * x0p2;
        double factor = den == 0 ? 0 : Math.sqrt(num / den);
        if (largeArc == sweep) factor = -factor;
        double cxp = factor * a * y0p / b, cyp = -factor * b * x0p / a;
        double cx = cosT * cxp - sinT * cyp + (x0 + x1) / 2.0;
        double cy = sinT * cxp + cosT * cyp + (y0 + y1) / 2.0;
        double ux = (x0p - cxp) / a, uy = (y0p - cyp) / b;
        double vx = (-x0p - cxp) / a, vy = (-y0p - cyp) / b;
        double startA = Math.atan2(uy, ux);
        double dot = ux * vx + uy * vy;
        double det = ux * vy - uy * vx;
        double dA = Math.atan2(det, dot);
        if (!sweep && dA > 0) dA -= 2.0 * Math.PI;
        if (sweep && dA < 0) dA += 2.0 * Math.PI;
        int segs = Math.max(1, (int) Math.ceil(Math.abs(dA) / (Math.PI / 4.0)));
        double delta = dA / segs;
        double alpha = (4.0 / 3.0) * Math.tan(delta / 4.0);
        for (int i = 0; i < segs; i++) {
            double t1 = startA + i * delta, t2 = t1 + delta;
            double c1 = Math.cos(t1), s1 = Math.sin(t1), c2 = Math.cos(t2), s2 = Math.sin(t2);
            double ep1x = c1 - alpha * s1, ep1y = s1 + alpha * c1;
            double ep2x = c2 + alpha * s2, ep2y = s2 - alpha * c2;
            double cp1x = cx + cosT * a * ep1x - sinT * b * ep1y, cp1y = cy + sinT * a * ep1x + cosT * b * ep1y;
            double cp2x = cx + cosT * a * ep2x - sinT * b * ep2y, cp2y = cy + sinT * a * ep2x + cosT * b * ep2y;
            double ex = cx + cosT * a * c2 - sinT * b * s2, ey = cy + sinT * a * c2 + cosT * b * s2;
            p.cubicTo((float) cp1x, (float) cp1y, (float) cp2x, (float) cp2y, (float) ex, (float) ey);
        }
    }
}
