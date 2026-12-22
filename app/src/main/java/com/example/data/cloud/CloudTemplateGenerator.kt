package com.example.data.cloud

import com.example.data.local.CharacterProfile
import com.example.data.video.VideoAspect
import com.example.domain.model.SrtCue
import com.example.domain.srt.SrtEngine
import org.json.JSONArray
import org.json.JSONObject

/**
 * Generates real, ready-to-run cloud rendering workflows and engine scripts
 * so weak mobile phones execute ZERO heavy CPU/RAM rendering locally.
 */
object CloudTemplateGenerator {

    fun buildPayloadJson(
        projectTitle: String,
        aspect: VideoAspect,
        fps: Int,
        resolution: CloudResolutionOption,
        engine: CloudRenderEngine,
        durationMs: Long,
        scriptText: String,
        cues: List<SrtCue>,
        animationCode: String,
        activeCharacter: CharacterProfile?,
        backgroundLayer: BackgroundLayerPreset?,
    ): String {
        val target = CloudRenderTarget.resolve(
            aspect = aspect,
            resolution = resolution,
            fpsOption = if (fps == 30) RenderFpsOption.FPS_30 else RenderFpsOption.FPS_60,
        )
        val cuesArr = JSONArray()
        cues.forEach { cue ->
            cuesArr.put(
                JSONObject()
                    .put("index", cue.index)
                    .put("startMs", cue.startMs)
                    .put("endMs", cue.endMs)
                    .put("text", cue.text)
            )
        }
        return JSONObject()
            .put("source", "ShrutiStudio")
            .put("projectTitle", projectTitle.ifBlank { "shruti_cloud_video" })
            .put("engine", engine.id)
            .put("aspectRatio", aspect.ratioKey)
            .put("width", target.width)
            .put("height", target.height)
            .put("fps", target.fps)
            .put("durationMs", durationMs.coerceAtLeast(3000L))
            .put("unicodeFont", "Noto Sans Bengali")
            .put("script", scriptText)
            .put("srt", SrtEngine.format(cues))
            .put("cues", cuesArr)
            .put("animationCode", animationCode)
            .apply {
                if (activeCharacter != null) {
                    put(
                        "characterSheet",
                        JSONObject()
                            .put("name", activeCharacter.name)
                            .put("description", activeCharacter.description)
                            .put("voiceId", activeCharacter.defaultVoiceId)
                    )
                }
                if (backgroundLayer != null) {
                    put(
                        "backgroundLayer",
                        JSONObject()
                            .put("name", backgroundLayer.name)
                            .put("primary", backgroundLayer.hexPrimary)
                            .put("secondary", backgroundLayer.hexSecondary)
                            .put("accent", backgroundLayer.hexAccent)
                            .put("description", backgroundLayer.description)
                    )
                }
            }
            .toString(2)
    }

    fun generateGitHubWorkflowYaml(
        engine: CloudRenderEngine,
        aspect: VideoAspect,
        fps: Int = 60,
        resolution: CloudResolutionOption = CloudResolutionOption.RES_1080P,
    ): String {
        val target = CloudRenderTarget.resolve(
            aspect = aspect,
            resolution = resolution,
            fpsOption = if (fps == 30) RenderFpsOption.FPS_30 else RenderFpsOption.FPS_60,
        )
        return when (engine) {
            CloudRenderEngine.HTML_PLAYWRIGHT -> """
                name: Shruti Cloud 60FPS Render (Playwright)
                on:
                  workflow_dispatch:
                    inputs:
                      project_title:
                        description: 'Video title'
                        default: 'shruti_video'
                      aspect_ratio:
                        default: '${aspect.ratioKey}'
                      fps:
                        default: '${target.fps}'
                      resolution:
                        default: '${resolution.id}'
                      payload_b64:
                        description: 'Optional base64 JSON payload'
                        required: false
                jobs:
                  render:
                    runs-on: ubuntu-latest
                    steps:
                      - uses: actions/checkout@v4
                      - name: Install Bengali Unicode fonts & FFmpeg
                        run: |
                          sudo apt-get update
                          sudo apt-get install -y ffmpeg fonts-noto-core fonts-beng
                      - uses: actions/setup-node@v4
                        with:
                          node-version: '20'
                      - name: Install Playwright Chromium
                        run: |
                          npm init -y
                          npm install playwright
                          npx playwright install --with-deps chromium
                      - name: Render 60 FPS MP4 from HTML/SVG/Canvas/GSAP
                        run: |
                          node render_playwright.mjs \
                            --width ${target.width} \
                            --height ${target.height} \
                            --fps ${'$'}{{ inputs.fps || '${target.fps}' }} \
                            --out output_60fps.mp4
                      - uses: actions/upload-artifact@v4
                        with:
                          name: shruti-video-60fps
                          path: output_60fps.mp4
            """.trimIndent()

            CloudRenderEngine.REMOTION -> """
                name: Shruti Cloud 60FPS Render (Remotion)
                on:
                  workflow_dispatch:
                    inputs:
                      project_title:
                        default: 'shruti_remotion'
                      fps:
                        default: '${target.fps}'
                      aspect_ratio:
                        default: '${aspect.ratioKey}'
                jobs:
                  render:
                    runs-on: ubuntu-latest
                    steps:
                      - uses: actions/checkout@v4
                      - name: Install Bengali Unicode fonts & FFmpeg
                        run: |
                          sudo apt-get update
                          sudo apt-get install -y ffmpeg fonts-noto-core fonts-beng
                      - uses: actions/setup-node@v4
                        with:
                          node-version: '20'
                      - run: npm ci
                      - name: Render Remotion 60 FPS Video
                        run: npx remotion render ShrutiScene output_60fps.mp4 --fps=${target.fps} --codec=h264
                      - uses: actions/upload-artifact@v4
                        with:
                          name: shruti-remotion-60fps
                          path: output_60fps.mp4
            """.trimIndent()

            CloudRenderEngine.MANIM -> """
                name: Shruti Cloud 60FPS Render (Manim)
                on:
                  workflow_dispatch:
                    inputs:
                      project_title:
                        default: 'shruti_manim'
                      fps:
                        default: '${target.fps}'
                jobs:
                  render:
                    runs-on: ubuntu-latest
                    steps:
                      - uses: actions/checkout@v4
                      - name: Install Manim deps & Bengali fonts
                        run: |
                          sudo apt-get update
                          sudo apt-get install -y ffmpeg libcairo2-dev libpango1.0-dev pkg-config fonts-noto-core fonts-beng
                      - uses: actions/setup-python@v5
                        with:
                          python-version: '3.11'
                      - run: pip install manim
                      - name: Render Manim 60 FPS MP4
                        run: manim -qh --fps ${target.fps} -r ${target.width},${target.height} scene.py ShrutiScene
                      - uses: actions/upload-artifact@v4
                        with:
                          name: shruti-manim-60fps
                          path: media/videos/**/*.mp4
            """.trimIndent()

            CloudRenderEngine.MOVIEPY_OPENCV -> """
                name: Shruti Cloud 60FPS Render (Python MoviePy/OpenCV/PyAV)
                on:
                  workflow_dispatch:
                    inputs:
                      project_title:
                        default: 'shruti_python'
                      fps:
                        default: '${target.fps}'
                jobs:
                  render:
                    runs-on: ubuntu-latest
                    steps:
                      - uses: actions/checkout@v4
                      - name: Install FFmpeg, Cairo & Bengali fonts
                        run: |
                          sudo apt-get update
                          sudo apt-get install -y ffmpeg libcairo2-dev libpango1.0-dev fonts-noto-core fonts-beng
                      - uses: actions/setup-python@v5
                        with:
                          python-version: '3.11'
                      - run: pip install moviepy opencv-python-headless pillow pycairo skia-python av
                      - run: python render_scene.py --width ${target.width} --height ${target.height} --fps ${target.fps}
                      - uses: actions/upload-artifact@v4
                        with:
                          name: shruti-python-60fps
                          path: output_60fps.mp4
            """.trimIndent()

            CloudRenderEngine.MOTION_CANVAS -> """
                name: Shruti Cloud 60FPS Render (Motion Canvas / Revideo)
                on:
                  workflow_dispatch:
                    inputs:
                      project_title:
                        default: 'shruti_motion_canvas'
                      fps:
                        default: '${target.fps}'
                jobs:
                  render:
                    runs-on: ubuntu-latest
                    steps:
                      - uses: actions/checkout@v4
                      - run: sudo apt-get update && sudo apt-get install -y ffmpeg fonts-noto-core fonts-beng
                      - uses: actions/setup-node@v4
                        with:
                          node-version: '20'
                      - run: npm ci && npx vite build
                      - uses: actions/upload-artifact@v4
                        with:
                          name: shruti-motion-canvas-bundle
                          path: output/
            """.trimIndent()

            CloudRenderEngine.FFMPEG_PIPELINE -> """
                name: Shruti Cloud 60FPS Render (FFmpeg)
                on:
                  workflow_dispatch:
                    inputs:
                      project_title:
                        default: 'shruti_ffmpeg'
                      fps:
                        default: '${target.fps}'
                jobs:
                  render:
                    runs-on: ubuntu-latest
                    steps:
                      - uses: actions/checkout@v4
                      - run: sudo apt-get update && sudo apt-get install -y ffmpeg fonts-noto-core fonts-beng
                      - run: bash render_ffmpeg.sh
                      - uses: actions/upload-artifact@v4
                        with:
                          name: shruti-ffmpeg-60fps
                          path: output_60fps.mp4
            """.trimIndent()
        }
    }

    fun generateEngineScript(
        engine: CloudRenderEngine,
        projectTitle: String,
        aspect: VideoAspect,
        fps: Int,
        resolution: CloudResolutionOption,
        durationMs: Long,
        cues: List<SrtCue>,
        animationCode: String,
        backgroundLayer: BackgroundLayerPreset?,
    ): String {
        val target = CloudRenderTarget.resolve(
            aspect = aspect,
            resolution = resolution,
            fpsOption = if (fps == 30) RenderFpsOption.FPS_30 else RenderFpsOption.FPS_60,
        )
        val durationSec = (durationMs.coerceAtLeast(3000L) / 1000.0)
        val bgPrimary = backgroundLayer?.hexPrimary ?: "#000000"
        val bgAccent = backgroundLayer?.hexAccent ?: "#A855F7"
        val safeTitle = projectTitle.ifBlank { "Shruti Studio Video" }.replace("\"", "'")

        return when (engine) {
            CloudRenderEngine.HTML_PLAYWRIGHT -> """
                // render_playwright.mjs — 100% Cloud 60 FPS Chromium + FFmpeg renderer (ZERO phone load)
                import { chromium } from 'playwright';
                import { spawn } from 'child_process';
                import fs from 'fs';

                const WIDTH = ${target.width};
                const HEIGHT = ${target.height};
                const FPS = ${target.fps};
                const DURATION_SEC = ${"%.2f".format(durationSec)};
                const TOTAL_FRAMES = Math.ceil(DURATION_SEC * FPS);

                const browser = await chromium.launch();
                const page = await browser.newPage({ viewport: { width: WIDTH, height: HEIGHT } });
                const html = fs.readFileSync('scene.html', 'utf8');
                await page.setContent(html, { waitUntil: 'networkidle' });

                const ffmpeg = spawn('ffmpeg', [
                  '-y', '-f', 'image2pipe', '-vcodec', 'png', '-r', String(FPS), '-i', '-',
                  '-c:v', 'libx264', '-pix_fmt', 'yuv420p', '-preset', 'medium', '-crf', '18',
                  'output_60fps.mp4'
                ]);

                for (let f = 0; f < TOTAL_FRAMES; f++) {
                  const timeMs = (f / FPS) * 1000;
                  await page.evaluate(({ t, total }) => {
                    if (typeof window.seekToTime === 'function') window.seekToTime(t, total);
                    for (const a of (document.getAnimations?.({ subtree: true }) || [])) {
                      a.pause(); a.currentTime = t;
                    }
                  }, { t: timeMs, total: DURATION_SEC * 1000 });
                  const buf = await page.screenshot({ type: 'png' });
                  ffmpeg.stdin.write(buf);
                }
                ffmpeg.stdin.end();
                await new Promise(r => ffmpeg.on('close', r));
                await browser.close();
            """.trimIndent()

            CloudRenderEngine.REMOTION -> """
                // ShrutiScene.tsx — Remotion 60 FPS Composition (Noto Sans Bengali ready)
                import React from 'react';
                import { AbsoluteFill, useCurrentFrame, useVideoConfig, interpolate } from 'remotion';

                export const ShrutiScene: React.FC = () => {
                  const frame = useCurrentFrame();
                  const { fps, durationInFrames } = useVideoConfig();
                  const opacity = interpolate(frame, [0, 20, durationInFrames - 20, durationInFrames], [0, 1, 1, 0]);
                  return (
                    <AbsoluteFill style={{ backgroundColor: '$bgPrimary', justifyContent: 'center', alignItems: 'center', fontFamily: '"Noto Sans Bengali", sans-serif', opacity }}>
                      <div style={{ color: '#FFFFFF', fontSize: 58, fontWeight: 700, textAlign: 'center', padding: 48, borderLeft: '8px solid $bgAccent' }}>
                        $safeTitle
                      </div>
                      <div style={{ color: '$bgAccent', fontSize: 28, marginTop: 18 }}>
                        ${target.width}×${target.height} • ${target.fps} FPS • ${cues.size} SRT Lines
                      </div>
                    </AbsoluteFill>
                  );
                };
            """.trimIndent()

            CloudRenderEngine.MANIM -> """
                # scene.py — Python Manim 60 FPS Cloud Scene
                from manim import *

                class ShrutiScene(Scene):
                    def construct(self):
                        self.camera.background_color = "$bgPrimary"
                        title = Text("$safeTitle", font="Noto Sans Bengali", color=WHITE, font_size=48)
                        accent = Line(LEFT * 3, RIGHT * 3, color="$bgAccent", stroke_width=6).next_to(title, DOWN)
                        self.play(Write(title), Create(accent), run_time=1.5)
                        self.wait(${"%.1f".format((durationSec - 1.5).coerceAtLeast(1.0))})
            """.trimIndent()

            CloudRenderEngine.MOVIEPY_OPENCV -> """
                # render_scene.py — MoviePy / OpenCV / Cairo / Skia / PyAV 60 FPS Cloud Template
                import argparse
                from moviepy.editor import ColorClip

                parser = argparse.ArgumentParser()
                parser.add_argument('--width', type=int, default=${target.width})
                parser.add_argument('--height', type=int, default=${target.height})
                parser.add_argument('--fps', type=int, default=${target.fps})
                args = parser.parse_args()

                # NOTE: For Bengali conjunct shaping, render text layers via PangoCairo or Playwright
                # before compositing frames with MoviePy/OpenCV/PyAV.
                clip = ColorClip(size=(args.width, args.height), color=(0, 0, 0), duration=${"%.2f".format(durationSec)})
                clip.write_videofile('output_60fps.mp4', fps=args.fps, codec='libx264', audio_codec='aac')
            """.trimIndent()

            CloudRenderEngine.MOTION_CANVAS -> """
                // scene.ts — Motion Canvas / Revideo 60 FPS Vector Scene
                import { makeScene2D, Rect, Txt } from '@motion-canvas/2d';
                import { all, createRef } from '@motion-canvas/core';

                export default makeScene2D(function* (view) {
                  view.fill('$bgPrimary');
                  const title = createRef<Txt>();
                  view.add(<Txt ref={title} text="$safeTitle" fill="#FFFFFF" fontFamily="Noto Sans Bengali" fontSize={56} opacity={0} />);
                  yield* all(title().opacity(1, 0.8));
                  yield* title().opacity(1, ${"%.2f".format((durationSec - 0.8).coerceAtLeast(1.0))});
                });
            """.trimIndent()

            CloudRenderEngine.FFMPEG_PIPELINE -> """
                #!/usr/bin/env bash
                # render_ffmpeg.sh — Cloud H.264 60 FPS + Bengali SRT + Audio mix
                ffmpeg -y \
                  -f lavfi -i color=c=$bgPrimary:s=${target.width}x${target.height}:r=${target.fps}:d=${"%.2f".format(durationSec)} \
                  -i voiceover.mp3 \
                  -vf "subtitles=subtitles.srt:force_style='FontName=Noto Sans Bengali,FontSize=20,PrimaryColour=&H00FFFFFF,OutlineColour=&H00000000,BorderStyle=1,Outline=2'" \
                  -c:v libx264 -pix_fmt yuv420p -r ${target.fps} -c:a aac -b:a 192k -shortest \
                  output_60fps.mp4
            """.trimIndent()
        } + if (animationCode.isNotBlank() && engine == CloudRenderEngine.HTML_PLAYWRIGHT) {
            "\n\n/* --- Attached scene.html (preview) ---\n${animationCode.take(600)}\n*/"
        } else {
            ""
        }
    }
}
