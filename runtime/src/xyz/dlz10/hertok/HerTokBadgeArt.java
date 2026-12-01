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
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * Clean Material You 3 vector renderer for all 32 HerTok badges.
 * Parsed directly from SVG path geometry with exact bounding-box centering.
 */
public final class HerTokBadgeArt {

    private static final String SCALLOP_512 =
        "M256.0,12.0 C290.1,12.0 306.7,35.0 331.3,42.1 C357.4,50.0 381.2,38.9 404.9,58.7 " +
        "C427.9,78.5 419.2,104.7 435.8,127.7 C451.7,149.8 477.8,157.8 487.3,186.3 " +
        "C496.0,214.0 477.0,232.2 477.0,256.0 C477.0,279.8 496.0,298.0 487.3,325.7 " +
        "C477.8,354.2 451.7,362.2 435.8,384.3 C419.2,407.3 427.9,433.5 404.9,453.3 " +
        "C381.2,473.1 357.4,462.0 331.3,469.9 C306.7,477.0 290.1,500.0 256.0,500.0 " +
        "C221.9,500.0 205.3,477.0 180.7,469.9 C154.6,462.0 130.8,473.1 107.1,453.3 " +
        "C84.1,433.5 92.8,407.3 76.2,384.3 C60.3,362.2 34.2,354.2 24.7,325.7 " +
        "C16.0,298.0 35.0,279.8 35.0,256.0 C35.0,232.2 16.0,214.0 24.7,186.3 " +
        "C34.2,157.8 60.3,149.8 76.2,127.7 C92.8,104.7 84.1,78.5 107.1,58.7 " +
        "C130.8,38.9 154.6,50.0 180.7,42.1 C205.3,35.0 221.9,12.0 256.0,12.0 Z";

    private static final class BadgeSpec {
        final int idx;
        final String code, title, container, bgHex, fgHex, d;
        final float vw, vh;
        final boolean evenOdd;
        BadgeSpec(int idx, String code, String title, String container, String bgHex, String fgHex,
                  String d, float vw, float vh, boolean evenOdd) {
            this.idx = idx;
            this.code = code;
            this.title = title;
            this.container = container;
            this.bgHex = bgHex;
            this.fgHex = fgHex;
            this.d = d;
            this.vw = vw;
            this.vh = vh;
            this.evenOdd = evenOdd;
        }
    }

    private static final BadgeSpec[] SPECS = {
        new BadgeSpec(0, "owner", "Создатель", "scallop", "#FFD54F", "#2B1B00", "M248 80a28 28 0 1 0-51.12 15.77l-26.79 33L146 73.4a28 28 0 1 0-36.06 0l-24.03 55.34l-26.79-33a28 28 0 1 0-26.6 12L47 194.63A16 16 0 0 0 62.78 208h130.44A16 16 0 0 0 209 194.63l14.47-86.85A28 28 0 0 0 248 80M128 40a12 12 0 1 1-12 12a12 12 0 0 1 12-12M24 80a12 12 0 1 1 12 12a12 12 0 0 1-12-12m196 12a12 12 0 1 1 12-12a12 12 0 0 1-12 12", 256.0f, 256.0f, false),
        new BadgeSpec(1, "verified", "Верификация", "scallop", "#00A8E8", "#FFFFFF", "m9.55 15.15l8.475-8.475q.3-.3.7-.3t.7.3t.3.713t-.3.712l-9.175 9.2q-.3.3-.7.3t-.7-.3L4.55 13q-.3-.3-.288-.712t.313-.713t.713-.3t.712.3z", 24.0f, 24.0f, false),
        new BadgeSpec(2, "hertok", "HerTok", "squircle", "#7C4DFF", "#FFFFFF", "M284 118 C299 154 330 180 374 188 L374 246 C334 241 304 227 284 206 L284 322 C284 374 242 412 192 412 C142 412 104 374 104 324 C104 274 142 236 192 236 C204 236 216 238 226 243 L226 301 C216 294 205 291 194 291 C175 291 160 305 160 324 C160 343 175 357 194 357 C215 357 229 343 229 320 L229 118 Z", 512.0f, 512.0f, true),
        new BadgeSpec(3, "friend", "Друг", "circle", "#FFD07B", "#362000", "M1 17.2q0-.85.438-1.562T2.6 14.55q1.55-.775 3.15-1.162T9 13t3.25.388t3.15 1.162q.725.375 1.163 1.088T17 17.2v.8q0 .825-.587 1.413T15 20H3q-.825 0-1.412-.587T1 18zM18.45 20q.275-.45.413-.962T19 18v-1q0-1.1-.612-2.113T16.65 13.15q1.275.15 2.4.513t2.1.887q.9.5 1.375 1.112T23 17v1q0 .825-.587 1.413T21 20zM6.175 10.825Q5 9.65 5 8t1.175-2.825T9 4t2.825 1.175T13 8t-1.175 2.825T9 12t-2.825-1.175m11.65 0Q16.65 12 15 12q-.275 0-.7-.062t-.7-.138q.675-.8 1.038-1.775T15 8t-.362-2.025T13.6 4.2q.35-.125.7-.163T15 4q1.65 0 2.825 1.175T19 8t-1.175 2.825", 24.0f, 24.0f, false),
        new BadgeSpec(4, "vip", "VIP", "scallop", "#F48FB1", "#3D071E", "M68 48 L188 48 L230 104 L128 214 L26 104 Z M82 62 L50 96 L94 96 Z M108 62 L148 62 L162 96 L94 96 Z M174 62 L206 96 L162 96 Z M54 114 L92 114 L116 184 Z M106 114 L150 114 L128 190 Z M164 114 L202 114 L140 184 Z", 256.0f, 256.0f, true),
        new BadgeSpec(5, "supporter", "Саппортер", "scallop", "#F2B8B5", "#4E1414", "M240 102c0 70-103.79 126.66-108.21 129a8 8 0 0 1-7.58 0C119.79 228.66 16 172 16 102a62.07 62.07 0 0 1 62-62c20.65 0 38.73 8.88 50 23.89C139.27 48.88 157.35 40 178 40a62.07 62.07 0 0 1 62 62", 256.0f, 256.0f, false),
        new BadgeSpec(6, "dev", "Разработчик", "squircle", "#CBE96B", "#192400", "M4.825 12.025L8.7 15.9q.275.275.275.7t-.275.7t-.7.275t-.7-.275l-4.6-4.6q-.15-.15-.213-.325T2.426 12t.063-.375t.212-.325l4.6-4.6q.3-.3.713-.3t.712.3t.3.713t-.3.712zm14.35-.05L15.3 8.1q-.275-.275-.275-.7t.275-.7t.7-.275t.7.275l4.6 4.6q.15.15.213.325t.062.375t-.062.375t-.213.325l-4.6 4.6q-.3.3-.7.288t-.7-.313t-.3-.712t.3-.713z", 24.0f, 24.0f, false),
        new BadgeSpec(7, "designer", "Дизайнер", "squircle", "#FFAB91", "#4A1404", "M200.77 53.89A103.27 103.27 0 0 0 128 24h-1.07A104 104 0 0 0 24 128c0 43 26.58 79.06 69.36 94.17A32 32 0 0 0 136 192a16 16 0 0 1 16-16h46.21a31.81 31.81 0 0 0 31.2-24.88a104.4 104.4 0 0 0 2.59-24a103.28 103.28 0 0 0-31.23-73.23M84 168a12 12 0 1 1 12-12a12 12 0 0 1-12 12m0-56a12 12 0 1 1 12-12a12 12 0 0 1-12 12m44-24a12 12 0 1 1 12-12a12 12 0 0 1-12 12m44 24a12 12 0 1 1 12-12a12 12 0 0 1-12 12", 256.0f, 256.0f, false),
        new BadgeSpec(8, "og", "OG", "scallop", "#E6D3B3", "#38240E", "M200 75.64V40a16 16 0 0 0-16-16H72a16 16 0 0 0-16 16v36a16.07 16.07 0 0 0 6.4 12.8l52.27 39.2l-52.27 39.2A16.07 16.07 0 0 0 56 180v36a16 16 0 0 0 16 16h112a16 16 0 0 0 16-16v-35.64a16.09 16.09 0 0 0-6.35-12.77L141.27 128l52.38-39.59A16.09 16.09 0 0 0 200 75.64M184 40v24H72V40Zm0 176H72v-36l56-42l56 42.35Z", 256.0f, 256.0f, false),
        new BadgeSpec(9, "beta", "Бета-тестер", "squircle", "#80CBC4", "#002B27", "M221.69 199.77L160 96.92V40h8a8 8 0 0 0 0-16H88a8 8 0 0 0 0 16h8v56.92L34.31 199.77A16 16 0 0 0 48 224h160a16 16 0 0 0 13.72-24.23Zm-90.08-42.91c-15.91-8.05-31.05-12.32-45.22-12.81l24.47-40.8a7.93 7.93 0 0 0 1.14-4.11V40h32v59.14a7.93 7.93 0 0 0 1.14 4.11L183.36 167c-11.96 2.34-29.07 1.34-51.75-10.14", 256.0f, 256.0f, false),
        new BadgeSpec(10, "donor_gold", "Меценат", "scallop", "#6B3FA0", "#FFE082", "M216 96a88 88 0 1 0-144 67.83V240a8 8 0 0 0 11.58 7.16L128 225l44.43 22.21a8.1 8.1 0 0 0 3.57.79a8 8 0 0 0 8-8v-76.17A87.85 87.85 0 0 0 216 96M56 96a72 72 0 1 1 72 72a72.08 72.08 0 0 1-72-72m16 0a56 56 0 1 1 56 56a56.06 56.06 0 0 1-56-56", 256.0f, 256.0f, false),
        new BadgeSpec(11, "fire", "Огонёк", "circle", "#FF8A65", "#3E1000", "M173.79 51.48a221.3 221.3 0 0 0-41.67-34.34a8 8 0 0 0-8.24 0a221.3 221.3 0 0 0-41.67 34.34C54.59 80.48 40 112.47 40 144a88 88 0 0 0 176 0c0-31.53-14.59-63.52-42.21-92.52M96 184c0-27.67 22.53-47.28 32-54.3c9.48 7 32 26.63 32 54.3a32 32 0 0 1-64 0", 256.0f, 256.0f, false),
        new BadgeSpec(12, "music", "Меломан", "circle", "#6EE7B7", "#022C1E", "M212.92 17.71a7.89 7.89 0 0 0-6.86-1.46l-128 32A8 8 0 0 0 72 56v110.1A36 36 0 1 0 88 196v-93.75l112-28v59.85a36 36 0 1 0 16 29.9V24a8 8 0 0 0-3.08-6.29", 256.0f, 256.0f, false),
        new BadgeSpec(13, "kitty", "Китик", "circle", "#FBCFE8", "#4A0D2B", "M222.83 33.54a16 16 0 0 0-18.14 3.15c-.14.14-.26.27-.38.41L187.05 57A111.28 111.28 0 0 0 69 57L51.69 37.1c-.12-.14-.24-.27-.38-.41a16 16 0 0 0-18.14-3.15A16.4 16.4 0 0 0 24 48.46V136c0 49 40.06 89.63 91.56 95.32a4 4 0 0 0 4.44-4v-32l-13.42-13.43a8.22 8.22 0 0 1-.41-11.37a8 8 0 0 1 11.49-.18L128 180.68l10.34-10.35a8 8 0 0 1 11.49.18a8.22 8.22 0 0 1-.41 11.37L136 195.31v32a4 4 0 0 0 4.44 4C191.94 225.62 232 185 232 136V48.46a16.4 16.4 0 0 0-9.17-14.92M84 152a12 12 0 1 1 12-12a12 12 0 0 1-12 12m20-64a8 8 0 1 1-16 0V69a8 8 0 0 1 16 0Zm32 0a8 8 0 1 1-16 0V64a8 8 0 0 1 16 0Zm16 0V69a8 8 0 0 1 16 0v19a8 8 0 1 1-16 0m20 64a12 12 0 1 1 12-12a12 12 0 0 1-12 12", 256.0f, 256.0f, false),
        new BadgeSpec(14, "moon", "Ночной", "circle", "#A5B4FC", "#191B52", "M240 96a8 8 0 0 1-8 8h-16v16a8 8 0 0 1-16 0v-16h-16a8 8 0 0 1 0-16h16V72a8 8 0 0 1 16 0v16h16a8 8 0 0 1 8 8m-96-40h8v8a8 8 0 0 0 16 0v-8h8a8 8 0 0 0 0-16h-8v-8a8 8 0 0 0-16 0v8h-8a8 8 0 0 0 0 16m65.14 94.33A88.07 88.07 0 0 1 105.67 46.86a8 8 0 0 0-10.6-9.06A96 96 0 1 0 218.2 160.93a8 8 0 0 0-9.06-10.6", 256.0f, 256.0f, false),
        new BadgeSpec(15, "spark", "Искра", "circle", "#DDD6FE", "#311B70", "M208 144a15.78 15.78 0 0 1-10.42 14.94L146 178l-19 51.62a15.92 15.92 0 0 1-29.88 0L78 178l-51.62-19a15.92 15.92 0 0 1 0-29.88L78 110l19-51.62a15.92 15.92 0 0 1 29.88 0L146 110l51.62 19A15.78 15.78 0 0 1 208 144m-56-96h16v16a8 8 0 0 0 16 0V48h16a8 8 0 0 0 0-16h-16V16a8 8 0 0 0-16 0v16h-16a8 8 0 0 0 0 16m88 32h-8v-8a8 8 0 0 0-16 0v8h-8a8 8 0 0 0 0 16h8v8a8 8 0 0 0 16 0v-8h8a8 8 0 0 0 0-16", 256.0f, 256.0f, false),
        new BadgeSpec(16, "rocket", "Ракета", "circle", "#93C5FD", "#0C234B", "M101.85 191.14C97.34 201 82.29 224 40 224a8 8 0 0 1-8-8c0-42.29 23-57.34 32.86-61.85a8 8 0 0 1 6.64 14.56c-6.43 2.93-20.62 12.36-23.12 38.91c26.55-2.5 36-16.69 38.91-23.12a8 8 0 1 1 14.56 6.64m122-144a16 16 0 0 0-15-15c-12.58-.75-44.73.4-71.4 27.07L88 108.7a8 8 0 0 1-11.33-11.31l26.56-26.57a4 4 0 0 0-2.82-6.82H74.35A15.9 15.9 0 0 0 63 68.68L28.7 103a16 16 0 0 0 9.07 27.16l38.47 5.37l44.21 44.21l5.37 38.49a15.94 15.94 0 0 0 10.78 12.92a16.1 16.1 0 0 0 5.1.83a15.9 15.9 0 0 0 11.3-4.68l34.32-34.3a16 16 0 0 0 4.68-11.35v-26.06a4 4 0 0 0-6.83-2.82l-26.57 26.56a8 8 0 0 1-11.71-.42a8.2 8.2 0 0 1 .6-11.1l49.27-49.27c26.69-26.68 27.84-58.83 27.09-71.42Z", 256.0f, 256.0f, false),
        new BadgeSpec(17, "bug_hunter", "Охотник за багами", "squircle", "#A7F3D0", "#04301E", "M168 92a12 12 0 1 1-12-12a12 12 0 0 1 12 12m-68-12a12 12 0 1 0 12 12a12 12 0 0 0-12-12m116 64a87.8 87.8 0 0 1-3 23l22.24 9.72A8 8 0 0 1 232 192a7.9 7.9 0 0 1-3.2-.67L207.38 182a88 88 0 0 1-158.76 0l-21.42 9.33a7.9 7.9 0 0 1-3.2.67a8 8 0 0 1-3.2-15.33L43 167a87.8 87.8 0 0 1-3-23v-8H16a8 8 0 0 1 0-16h24v-8a87.8 87.8 0 0 1 3-23l-22.2-9.67a8 8 0 1 1 6.4-14.66L48.62 74a88 88 0 0 1 158.76 0l21.42-9.36a8 8 0 0 1 6.4 14.66L213 89.05a87.8 87.8 0 0 1 3 23v8h24a8 8 0 0 1 0 16h-24Zm-80 0a8 8 0 0 0-16 0v64a8 8 0 0 0 16 0Zm64-32a72 72 0 0 0-144 0v8h144Z", 256.0f, 256.0f, false),
        new BadgeSpec(18, "moderator", "Модератор", "scallop", "#38BDF8", "#042436", "M208 40H48a16 16 0 0 0-16 16v56c0 52.72 25.52 84.67 46.93 102.19c23.06 18.86 46 25.26 47 25.53a8 8 0 0 0 4.2 0c1-.27 23.91-6.67 47-25.53C198.48 196.67 224 164.72 224 112V56a16 16 0 0 0-16-16m-34.32 69.66l-56 56a8 8 0 0 1-11.32 0l-24-24a8 8 0 0 1 11.32-11.32L112 148.69l50.34-50.35a8 8 0 0 1 11.32 11.32Z", 256.0f, 256.0f, false),
        new BadgeSpec(19, "hermax", "HerMax", "squircle", "#C4B5FD", "#281459", "M74 44 A22 22 0 0 1 96 66 L96 190 A22 22 0 0 1 52 190 L52 66 A22 22 0 0 1 74 44 Z M182 44 A22 22 0 0 1 204 66 L204 190 A22 22 0 0 1 160 190 L160 66 A22 22 0 0 1 182 44 Z M74 108 L182 108 L182 148 L74 148 Z", 256.0f, 256.0f, false),
        new BadgeSpec(20, "lightning", "Молния", "circle", "#FDE047", "#302400", "m213.85 125.46l-112 120a8 8 0 0 1-13.69-7l14.66-73.33l-57.63-21.64a8 8 0 0 1-3-13l112-120a8 8 0 0 1 13.69 7l-14.7 73.41l57.63 21.61a8 8 0 0 1 3 12.95Z", 256.0f, 256.0f, false),
        new BadgeSpec(21, "ghost", "Призрак", "circle", "#CBD5E1", "#1E293B", "M128 24a96.11 96.11 0 0 0-96 96v96a8 8 0 0 0 13.07 6.19l24.26-19.85l24.27 19.85a8 8 0 0 0 10.13 0L128 202.34l24.27 19.85a8 8 0 0 0 10.13 0l24.27-19.85l24.26 19.85A8 8 0 0 0 224 216v-96a96.11 96.11 0 0 0-96-96m-28 104a12 12 0 1 1 12-12a12 12 0 0 1-12 12m56 0a12 12 0 1 1 12-12a12 12 0 0 1-12 12", 256.0f, 256.0f, false),
        new BadgeSpec(22, "infinity", "Вечность", "circle", "#5EEAD4", "#042B28", "M216 40H40a16 16 0 0 0-16 16v144a16 16 0 0 0 16 16h176a16 16 0 0 0 16-16V56a16 16 0 0 0-16-16m-11.72 116.28a40 40 0 0 1-56.4.17l-50.59-45.11L97 111a24 24 0 1 0 0 34c.36-.36.71-.73 1-1.1a8 8 0 1 1 12 10.6c-.55.62-1.13 1.23-1.71 1.81a40 40 0 1 1-.17-56.73l50.58 45.11l.33.31a24 24 0 1 0-.03-34c-.36.36-.7.72-1 1.1a8 8 0 0 1-12-10.59c.54-.62 1.12-1.24 1.71-1.82a40 40 0 0 1 56.57 56.56Z", 256.0f, 256.0f, false),
        new BadgeSpec(23, "angel", "Ангел", "scallop", "#FEF08A", "#3D2F00", "M82 54 A46 17 0 1 0 174 54 A46 17 0 1 0 82 54 Z M100 54 A28 7 0 1 0 156 54 A28 7 0 1 0 100 54 Z M128 112 C110 102 72 82 28 88 C20 90 20 112 36 124 C50 134 66 138 78 140 C56 142 38 150 44 164 C52 178 82 178 98 172 C82 182 70 192 80 202 C92 212 114 202 128 192 C142 202 164 212 176 202 C186 192 174 182 158 172 C174 178 204 178 212 164 C218 150 200 142 178 140 C190 138 206 134 220 124 C236 112 236 90 228 88 C184 82 146 102 128 112 Z", 256.0f, 256.0f, true),
        new BadgeSpec(24, "devil", "Демон", "scallop", "#FCA5A5", "#4C0B0B", "M128 24 L154 70 L140 70 L140 132 C164 132 184 114 190 78 C192 64 182 48 170 40 C198 44 218 68 216 98 C213 136 184 160 140 160 L140 226 A12 12 0 0 1 116 226 L116 160 C72 160 43 136 40 98 C38 68 58 44 86 40 C74 48 64 64 66 78 C72 114 92 132 116 132 L116 70 L102 70 Z", 256.0f, 256.0f, false),
        new BadgeSpec(25, "cherry", "Вишня", "circle", "#881337", "#FFD1DC", "M178.42 72a75 75 0 0 0-10.21.37a91.9 91.9 0 0 0-21.59-25.09c-37.84-30.49-89.57-23.51-91.75-23.2A8 8 0 0 0 48 31.43a8.19 8.19 0 0 0 3.69 7.32c17.4 11.68 25.37 30.91 28.7 49.65a72.08 72.08 0 1 0 16.26.14C93.54 68.59 86.56 52 76 39.37c16.67.72 41.24 4.78 60.64 20.48a74.8 74.8 0 0 1 15 16.39c-1.9.69-3.79 1.44-5.65 2.29a8.42 8.42 0 0 0-4.49 4.63a8 8 0 0 0 2.41 9a89 89 0 0 1 13.59 14a3.6 3.6 0 0 0 .65.65C160 108.15 165.83 112 176 112c12.15 0 18.18-5.51 18.43-5.75l-.09.09a8 8 0 1 1 11.32 11.32C204.6 118.72 194.77 128 176 128h-1.61a3 3 0 0 0-3 4a87.9 87.9 0 0 1-7 71.6a8.4 8.4 0 0 0-1 6.24a8 8 0 0 0 7.16 6c1.78.13 3.59.2 5.37.2a72 72 0 0 0 2.42-144Zm-72 50.21l-.09.09a8 8 0 0 1 11.32 11.32C116.6 134.72 106.77 144 88 144s-28.6-9.28-29.66-10.34a8 8 0 0 1 11.32-11.32l-.09-.09c.25.24 6.28 5.75 18.43 5.75s18.18-5.51 18.43-5.75Z", 256.0f, 256.0f, false),
        new BadgeSpec(26, "cyber", "Кибер", "squircle", "#67E8F9", "#032A33", "M104 104h48v48h-48Zm136 48a8 8 0 0 1-8 8h-16v40a16 16 0 0 1-16 16h-40v16a8 8 0 0 1-16 0v-16h-32v16a8 8 0 0 1-16 0v-16H56a16 16 0 0 1-16-16v-40H24a8 8 0 0 1 0-16h16v-32H24a8 8 0 0 1 0-16h16V56a16 16 0 0 1 16-16h40V24a8 8 0 0 1 16 0v16h32V24a8 8 0 0 1 16 0v16h40a16 16 0 0 1 16 16v40h16a8 8 0 0 1 0 16h-16v32h16a8 8 0 0 1 8 8m-72-56a8 8 0 0 0-8-8H96a8 8 0 0 0-8 8v64a8 8 0 0 0 8 8h64a8 8 0 0 0 8-8Z", 256.0f, 256.0f, false),
        new BadgeSpec(27, "creator_media", "Автор контента", "squircle", "#F9A8D4", "#4A0B2B", "M216 104H102.09L210 75.51a8 8 0 0 0 5.68-9.84l-8.16-30a15.93 15.93 0 0 0-19.42-11.13L35.81 64.74a15.75 15.75 0 0 0-9.7 7.4a15.5 15.5 0 0 0-1.55 12L32 111.56V200a16 16 0 0 0 16 16h160a16 16 0 0 0 16-16v-88a8 8 0 0 0-8-8m-23.84-64l6 22.07L164.57 71l-28.13-16.28ZM77.55 70.27l28.12 16.24l-59.6 15.73l-6-22.08Z", 256.0f, 256.0f, false),
        new BadgeSpec(28, "legend", "Легенда", "scallop", "#E8B04A", "#2B1800", "M232 64h-24V48a8 8 0 0 0-8-8H56a8 8 0 0 0-8 8v16H24A16 16 0 0 0 8 80v16a40 40 0 0 0 40 40h3.65A80.13 80.13 0 0 0 120 191.61V216H96a8 8 0 0 0 0 16h64a8 8 0 0 0 0-16h-24v-24.42c31.94-3.23 58.44-25.64 68.08-55.58H208a40 40 0 0 0 40-40V80a16 16 0 0 0-16-16M48 120a24 24 0 0 1-24-24V80h24v32q0 4 .39 8Zm184-24a24 24 0 0 1-24 24h-.5a82 82 0 0 0 .5-8.9V80h24Z", 256.0f, 256.0f, false),
        new BadgeSpec(29, "snowflake", "Снежинка", "circle", "#BAE6FD", "#08293E", "M128 24a104 104 0 1 0 104 104A104.11 104.11 0 0 0 128 24m42.37 119.22l18.94-6.76a8 8 0 1 1 5.38 15.08l-15.48 5.52l4.52 16.87a8 8 0 0 1-5.66 9.8a8.2 8.2 0 0 1-2.07.27a8 8 0 0 1-7.73-5.93l-5.57-20.8l-26.7-15.41v30.83l13.66 13.65a8 8 0 0 1-11.32 11.32L128 187.31l-10.34 10.35a8 8 0 0 1-11.32-11.32L120 172.69v-30.83l-26.7 15.41l-5.57 20.8A8 8 0 0 1 80 184a8.2 8.2 0 0 1-2.07-.27a8 8 0 0 1-5.66-9.8l4.52-16.87l-15.48-5.52a8 8 0 0 1 5.38-15.08l18.94 6.76L112 128l-26.37-15.22l-18.94 6.76A8.2 8.2 0 0 1 64 120a8 8 0 0 1-2.69-15.54l15.48-5.52l-4.52-16.87a8 8 0 0 1 15.46-4.14l5.57 20.8l26.7 15.41V83.31l-13.66-13.65a8 8 0 0 1 11.32-11.32L128 68.69l10.34-10.35a8 8 0 0 1 11.32 11.32L136 83.31v30.83l26.7-15.41l5.57-20.8a8 8 0 0 1 15.46 4.14l-4.52 16.87l15.48 5.52A8 8 0 0 1 192 120a8.2 8.2 0 0 1-2.69-.46l-18.94-6.76L144 128Z", 256.0f, 256.0f, false),
        new BadgeSpec(30, "clover", "Удача", "circle", "#86EFAC", "#052E16", "M228 120c0 22.63-6 36.72-17.93 41.87a27.3 27.3 0 0 1-11 2.13a41.8 41.8 0 0 1-8.4-.93a4.05 4.05 0 0 1-2.52-1.64a368.5 368.5 0 0 0-47.75-55.26a8 8 0 0 0-11 11.62c14.84 13.91 64.13 63.49 78.32 120.27a8 8 0 0 1-5.82 9.7a8 8 0 0 1-1.9.24a8 8 0 0 1-7.75-6.06c-4.12-16.47-11.65-32.48-20.46-47.09a25.9 25.9 0 0 1-1.9 7.21C164.72 214 150.63 220 128 220s-36.72-6-41.88-17.94c-5.45-12.58-.39-30.82 15-54.21c.68-1 1.36-2 2-3l-3 2C82.84 158.27 68.35 164 56.89 164a27.3 27.3 0 0 1-11-2.13C34 156.72 28 142.63 28 120s6-36.72 17.93-41.88c12.59-5.45 30.83-.39 54.22 15l3 2l-2-3c-15.41-23.39-20.47-41.63-15-54.22C91.28 26 105.37 20 128 20s36.72 6 41.88 17.93c5.45 12.59.39 30.83-15 54.22q-1 1.53-2 3l3-2c23.39-15.41 41.63-20.47 54.22-15C222 83.28 228 97.37 228 120", 256.0f, 256.0f, false),
        new BadgeSpec(31, "cosmic", "Космос", "scallop", "#C084FC", "#28064B", "M245.11 60.68c-7.65-13.19-27.85-16.16-58.5-8.66a96 96 0 0 0-153.8 88.28C5.09 169 5.49 186 10.9 195.32C16 204.16 26.64 208 40.64 208a124 124 0 0 0 28.79-4a96 96 0 0 0 153.78-88.25c12.51-13 20.83-25.35 23.66-35.92c1.96-7.32 1.37-13.76-1.76-19.15m-13.69 15c-6.11 22.78-48.65 57.31-87.52 79.64c-67.81 39-113.62 41.52-119.16 32c-1.46-2.51-.65-7.24 2.22-13a80 80 0 0 1 10.28-15.05a95.5 95.5 0 0 0 6.23 14.18a4 4 0 0 0 4 2.12a122 122 0 0 0 16.95-3.32c21.23-5.55 46.63-16.48 71.52-30.78s47-30.66 62.45-46.15a123 123 0 0 0 11.31-12.87a4 4 0 0 0 .17-4.52a96 96 0 0 0-9.1-12.46c14.21-2.35 27.37-2.17 30.5 3.24c.92 1.57.97 3.92.15 6.98Z", 256.0f, 256.0f, false)
    };

    private static Path sScallopPath;
    private static final Path[] sGlyphCache = new Path[SPECS.length];
    private static final RectF[] sBoundsCache = new RectF[SPECS.length];

    private HerTokBadgeArt() {}

    public static String defaultColorHex(int idx) {
        int safe = Math.max(0, Math.min(SPECS.length - 1, idx));
        return SPECS[safe].bgHex;
    }

    private static synchronized Path getScallopPath() {
        if (sScallopPath == null) {
            sScallopPath = parseSvg(SCALLOP_512, false);
        }
        return sScallopPath;
    }

    private static synchronized Path getGlyphPath(int idx, RectF outBounds) {
        BadgeSpec sp = SPECS[idx];
        if (sGlyphCache[idx] == null) {
            Path p = parseSvg(sp.d, sp.evenOdd);
            RectF b = new RectF();
            p.computeBounds(b, true);
            sGlyphCache[idx] = p;
            sBoundsCache[idx] = b;
        }
        outBounds.set(sBoundsCache[idx]);
        return sGlyphCache[idx];
    }

    public static Drawable createDrawable(int idx, String customHex, int size, int leftGap) {
        return new M3BadgeDrawable(idx, customHex, size, leftGap);
    }

    public static class M3BadgeDrawable extends Drawable {
        private final int idx;
        private final int bgColor;
        private final int fgColor;
        private final int size;
        private final int leftGap;
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path workContainer = new Path();
        private final Path workGlyph = new Path();
        private final Matrix workMx = new Matrix();
        private final RectF glyphBounds = new RectF();

        public M3BadgeDrawable(int idx, String customHex, int size, int leftGap) {
            this.idx = Math.max(0, Math.min(SPECS.length - 1, idx));
            this.size = Math.max(1, size);
            this.leftGap = Math.max(0, leftGap);
            BadgeSpec sp = SPECS[this.idx];
            int defBg = Color.parseColor(sp.bgHex);
            int defFg = Color.parseColor(sp.fgHex);
            int resolvedBg = parseColorSafe(customHex, defBg);
            boolean overridden = customHex != null && !customHex.trim().isEmpty() && resolvedBg != defBg;
            this.bgColor = resolvedBg;
            this.fgColor = overridden ? contrastInk(resolvedBg) : defFg;
            bgPaint.setStyle(Paint.Style.FILL);
            bgPaint.setColor(this.bgColor);
            fgPaint.setStyle(Paint.Style.FILL);
            fgPaint.setColor(this.fgColor);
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

            if ("scallop".equals(sp.container)) {
                workMx.reset();
                workMx.postScale(s / 512f, s / 512f);
                workMx.postTranslate(x0, y0);
                workContainer.set(getScallopPath());
                workContainer.transform(workMx);
                canvas.drawPath(workContainer, bgPaint);
            } else if ("squircle".equals(sp.container)) {
                float m = s * 0.055f;
                float r = s * 0.28f;
                canvas.drawRoundRect(x0 + m, y0 + m, x0 + s - m, y0 + s - m, r, r, bgPaint);
            } else {
                float m = s * 0.045f;
                canvas.drawOval(x0 + m, y0 + m, x0 + s - m, y0 + s - m, bgPaint);
            }

            Path raw = getGlyphPath(idx, glyphBounds);
            float bw = glyphBounds.width();
            float bh = glyphBounds.height();
            if (bw <= 0f || bh <= 0f) return;

            float target = "scallop".equals(sp.container) ? s * 0.49f : s * 0.53f;
            float scale = target / Math.max(bw, bh);
            workMx.reset();
            workMx.postTranslate(-glyphBounds.centerX(), -glyphBounds.centerY());
            workMx.postScale(scale, scale);
            workMx.postTranslate(x0 + s * 0.5f, y0 + s * 0.5f);
            workGlyph.set(raw);
            workGlyph.transform(workMx);
            canvas.drawPath(workGlyph, fgPaint);
        }

        @Override
        public void setAlpha(int alpha) {
            bgPaint.setAlpha(alpha);
            fgPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            bgPaint.setColorFilter(colorFilter);
            fgPaint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static int contrastInk(int bg) {
        double lum = 0.299 * Color.red(bg) + 0.587 * Color.green(bg) + 0.114 * Color.blue(bg);
        return lum > 158.0 ? 0xFF1A1C1E : Color.WHITE;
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
