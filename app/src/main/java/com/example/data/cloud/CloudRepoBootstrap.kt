package com.example.data.cloud

/**
 * Bundled GitHub Actions workflow & Playwright 60 FPS renderer files so users
 * can bootstrap a brand-new empty GitHub repository in 1 tap directly from Shruti Studio.
 */
object CloudRepoBootstrap {

    val renderVideoWorkflowYaml: String = """
        name: Shruti Cloud 60FPS Video Render

        on:
          workflow_dispatch:
            inputs:
              project_title:
                description: 'Output video title'
                required: false
                default: 'shruti_video'
              aspect_ratio:
                description: 'Aspect ratio (9:16, 16:9, or 1:1)'
                required: false
                default: '9:16'
              fps:
                description: 'Frames per second (30 or 60)'
                required: false
                default: '60'
              resolution:
                description: 'Resolution (720p, 1080p, or 1440p)'
                required: false
                default: '1080p'
              payload_b64:
                description: 'Optional Base64 JSON payload sent from Shruti Studio'
                required: false
                default: ''
              burn_srt:
                description: 'Burn SRT subtitles into video (true/false)'
                required: false
                default: 'false'

        permissions:
          contents: read

        concurrency:
          group: shruti-video-render-${'$'}{{ github.ref }}
          cancel-in-progress: true

        jobs:
          render:
            runs-on: ubuntu-latest
            timeout-minutes: 25

            steps:
              - name: Checkout repository
                uses: actions/checkout@v4

              - name: Install FFmpeg and Bengali Unicode fonts
                run: |
                  sudo apt-get update
                  sudo apt-get install -y ffmpeg fonts-noto-core fonts-beng

              - name: Setup Node.js 20
                uses: actions/setup-node@v4
                with:
                  node-version: '20'

              - name: Install Playwright & Chromium
                run: |
                  npm init -y > /dev/null 2>&1 || true
                  npm install --no-save playwright
                  npx playwright install --with-deps chromium

              - name: Prepare scene HTML, SRT, and target dimensions
                id: prep
                env:
                  PAYLOAD_B64: ${'$'}{{ inputs.payload_b64 }}
                  ASPECT_RATIO: ${'$'}{{ inputs.aspect_ratio }}
                  RESOLUTION: ${'$'}{{ inputs.resolution }}
                  INPUT_FPS: ${'$'}{{ inputs.fps }}
                  INPUT_BURN_SRT: ${'$'}{{ inputs.burn_srt }}
                run: |
                  node -e '
                    const fs = require("node:fs");
                    const aspect = (process.env.ASPECT_RATIO || "9:16").trim();
                    const res = (process.env.RESOLUTION || "1080p").trim().toLowerCase();
                    const shortSide = res === "720p" ? 720 : (res === "1440p" ? 1440 : 1080);
                    const longSide = res === "720p" ? 1280 : (res === "1440p" ? 2560 : 1920);
                    let width = shortSide, height = longSide;
                    if (aspect === "16:9") { width = longSide; height = shortSide; }
                    else if (aspect === "1:1") { width = shortSide; height = shortSide; }

                    let fps = parseInt(process.env.INPUT_FPS || "60", 10);
                    if (fps !== 30 && fps !== 60) fps = 60;

                    let htmlPath = "cloud-render/scene.html";
                    let srtPath = "cloud-render/subtitles.srt";
                    let durationSec = 0;

                    const b64 = (process.env.PAYLOAD_B64 || "").trim();
                    if (b64.length > 0) {
                      try {
                        const payload = JSON.parse(Buffer.from(b64, "base64").toString("utf8"));
                        if (payload.width && payload.height) {
                          width = Number(payload.width);
                          height = Number(payload.height);
                        }
                        if (payload.fps) {
                          fps = Number(payload.fps) === 30 ? 30 : 60;
                        }
                        if (payload.durationMs && Number(payload.durationMs) > 0) {
                          durationSec = Number(payload.durationMs) / 1000;
                        }
                        if (payload.animationCode && String(payload.animationCode).trim().length > 20) {
                          fs.writeFileSync("cloud-render/payload_scene.html", String(payload.animationCode), "utf8");
                          htmlPath = "cloud-render/payload_scene.html";
                        }
                        if (payload.srt && String(payload.srt).trim().length > 0) {
                          fs.writeFileSync("cloud-render/payload_subtitles.srt", String(payload.srt), "utf8");
                          srtPath = "cloud-render/payload_subtitles.srt";
                        }
                      } catch (e) {
                        console.warn("Could not decode payload_b64, falling back to repo files:", e.message);
                      }
                    }

                    if (!fs.existsSync(htmlPath)) {
                      throw new Error("No scene HTML found! Upload cloud-render/scene.html or send HTML from Shruti Studio.");
                    }

                    const audioPath = fs.existsSync("cloud-render/audio.mp3")
                      ? "cloud-render/audio.mp3"
                      : (fs.existsSync("cloud-render/audio.wav") ? "cloud-render/audio.wav" : "");

                    const burnSrt = (process.env.INPUT_BURN_SRT || "false").trim().toLowerCase() === "true";

                    const out = process.env.GITHUB_OUTPUT;
                    fs.appendFileSync(out, `width=${'$'}{width}\n`);
                    fs.appendFileSync(out, `height=${'$'}{height}\n`);
                    fs.appendFileSync(out, `fps=${'$'}{fps}\n`);
                    fs.appendFileSync(out, `html_path=${'$'}{htmlPath}\n`);
                    fs.appendFileSync(out, `srt_path=${'$'}{srtPath}\n`);
                    fs.appendFileSync(out, `audio_path=${'$'}{audioPath}\n`);
                    fs.appendFileSync(out, `duration_sec=${'$'}{durationSec}\n`);
                    fs.appendFileSync(out, `burn_srt=${'$'}{burnSrt}\n`);
                  '

              - name: Render 60 FPS MP4
                run: |
                  node cloud-render/render_playwright.mjs \
                    --html "${'$'}{{ steps.prep.outputs.html_path }}" \
                    --width "${'$'}{{ steps.prep.outputs.width }}" \
                    --height "${'$'}{{ steps.prep.outputs.height }}" \
                    --fps "${'$'}{{ steps.prep.outputs.fps }}" \
                    --duration "${'$'}{{ steps.prep.outputs.duration_sec }}" \
                    --audio "${'$'}{{ steps.prep.outputs.audio_path }}" \
                    --srt "${'$'}{{ steps.prep.outputs.srt_path }}" \
                    --burn-srt "${'$'}{{ steps.prep.outputs.burn_srt }}" \
                    --out output_60fps.mp4

              - name: Upload rendered MP4 artifact
                uses: actions/upload-artifact@v4
                with:
                  name: shruti-video-60fps
                  path: output_60fps.mp4
                  retention-days: 14
    """.trimIndent()

    val renderPlaywrightMjs: String = """
        import fs from 'node:fs';
        import path from 'node:path';
        import { spawn, execFileSync } from 'node:child_process';
        import { pathToFileURL } from 'node:url';
        import { chromium } from 'playwright';

        function parseArgs(argv) {
          const args = {
            html: 'cloud-render/scene.html',
            width: 1080,
            height: 1920,
            fps: 60,
            duration: 0,
            audio: '',
            srt: '',
            burnSrt: false,
            out: 'output_60fps.mp4',
          };
          for (let i = 2; i < argv.length; i++) {
            const k = argv[i];
            const v = argv[i + 1];
            if (k === '--html' && v) { args.html = v; i++; }
            else if (k === '--width' && v) { args.width = parseInt(v, 10) || 1080; i++; }
            else if (k === '--height' && v) { args.height = parseInt(v, 10) || 1920; i++; }
            else if (k === '--fps' && v) { args.fps = parseInt(v, 10) || 60; i++; }
            else if (k === '--duration' && v) { args.duration = parseFloat(v) || 0; i++; }
            else if (k === '--audio' && v) { args.audio = v; i++; }
            else if (k === '--srt' && v) { args.srt = v; i++; }
            else if (k === '--burn-srt' && v) { args.burnSrt = v === 'true' || v === '1'; i++; }
            else if (k === '--out' && v) { args.out = v; i++; }
          }
          return args;
        }

        function probeDurationSec(filePath) {
          try {
            const out = execFileSync('ffprobe', [
              '-v', 'error',
              '-show_entries', 'format=duration',
              '-of', 'default=noprint_wrappers=1:nokey=1',
              filePath,
            ], { encoding: 'utf8' }).trim();
            const val = parseFloat(out);
            return Number.isFinite(val) && val > 0 ? val : 0;
          } catch {
            return 0;
          }
        }

        function escapeFilterPath(p) {
          return p.replace(/\\/g, '/').replace(/:/g, '\\:').replace(/'/g, "\\'");
        }

        async function main() {
          const args = parseArgs(process.argv);
          const htmlPath = path.resolve(args.html);
          if (!fs.existsSync(htmlPath)) {
            throw new Error(`HTML scene file not found: ${'$'}{htmlPath}`);
          }

          const hasAudio = args.audio && fs.existsSync(args.audio);
          const hasSrt = args.burnSrt && args.srt && fs.existsSync(args.srt) && fs.readFileSync(args.srt, 'utf8').trim().length > 0;

          const browser = await chromium.launch({
            headless: true,
            args: [
              '--no-sandbox',
              '--disable-setuid-sandbox',
              '--disable-dev-shm-usage',
              '--disable-gpu-sandbox',
            ],
          });

          const context = await browser.newContext({
            viewport: { width: args.width, height: args.height },
            deviceScaleFactor: 1,
          });
          const page = await context.newPage();

          const fileUrl = pathToFileURL(htmlPath).href;
          await page.goto(fileUrl, { waitUntil: 'networkidle' }).catch(async () => {
            await page.goto(fileUrl, { waitUntil: 'load' });
          });
          await page.evaluate(async () => {
            if (document.fonts && document.fonts.ready) {
              await document.fonts.ready;
            }
          });
          await page.waitForTimeout(200);

          const pageMeta = await page.evaluate(() => ({
            hasSetFrame: typeof window.setFrame === 'function',
            hasSeekTo: typeof window.seekTo === 'function',
            hasRenderFrame: typeof window.renderFrame === 'function',
            totalDurationSec: Number(window.TOTAL_DURATION_SEC || window.DURATION_SEC || 0) || 0,
          }));

          const audioDurationSec = hasAudio ? probeDurationSec(args.audio) : 0;
          let durationSec = args.duration > 0
            ? args.duration
            : (pageMeta.totalDurationSec > 0 ? pageMeta.totalDurationSec : (audioDurationSec > 0 ? audioDurationSec : 10));
          durationSec = Math.max(1, Math.min(durationSec, 600));

          const totalFrames = Math.ceil(durationSec * args.fps);

          const ffmpegArgs = [
            '-y',
            '-f', 'image2pipe',
            '-vcodec', 'mjpeg',
            '-framerate', String(args.fps),
            '-i', '-',
          ];
          if (hasAudio) {
            ffmpegArgs.push('-i', path.resolve(args.audio));
          }
          if (hasSrt) {
            const escapedSrt = escapeFilterPath(path.resolve(args.srt));
            const style = 'FontName=Noto Sans Bengali,FontSize=20,PrimaryColour=&H00FFFFFF,OutlineColour=&H00000000,BorderStyle=1,Outline=2,Alignment=2,MarginV=120';
            ffmpegArgs.push('-vf', `subtitles='${'$'}{escapedSrt}':force_style='${'$'}{style}'`);
          }
          ffmpegArgs.push(
            '-c:v', 'libx264',
            '-preset', 'medium',
            '-crf', '18',
            '-pix_fmt', 'yuv420p',
            '-r', String(args.fps),
            '-movflags', '+faststart',
          );
          if (hasAudio) {
            ffmpegArgs.push('-c:a', 'aac', '-b:a', '192k', '-shortest');
          }
          ffmpegArgs.push(path.resolve(args.out));

          const ffmpeg = spawn('ffmpeg', ffmpegArgs, { stdio: ['pipe', 'inherit', 'inherit'] });
          const ffmpegExit = new Promise((resolve, reject) => {
            ffmpeg.on('error', reject);
            ffmpeg.on('close', (code) => {
              if (code === 0) resolve();
              else reject(new Error(`FFmpeg exited with code ${'$'}{code}`));
            });
          });

          const cdp = await context.newCDPSession(page);
          const isDeterministic = pageMeta.hasSetFrame || pageMeta.hasSeekTo || pageMeta.hasRenderFrame;
          if (!isDeterministic) {
            await page.evaluate(() => {
              document.querySelectorAll('audio, video').forEach((el) => {
                try { el.muted = true; } catch {}
              });
              const candidates = Array.from(document.querySelectorAll('button, [role="button"]'));
              const playBtn = candidates.find((el) => {
                const text = `${'$'}{el.id || ''} ${'$'}{el.className || ''} ${'$'}{el.getAttribute('aria-label') || ''} ${'$'}{el.textContent || ''}`.toLowerCase();
                return text.includes('play') || text.includes('▶') || text.includes('►') || text.includes('শুরু');
              });
              if (playBtn) playBtn.click();
            });
            await page.waitForTimeout(100);
          }
          const startWall = Date.now();

          for (let frame = 0; frame < totalFrames; frame++) {
            const t = frame / args.fps;
            if (pageMeta.hasSetFrame) {
              await page.evaluate(({ f, fps }) => window.setFrame(f, fps), { f: frame, fps: args.fps });
            } else if (pageMeta.hasSeekTo) {
              await page.evaluate((timeSec) => window.seekTo(timeSec), t);
            } else if (pageMeta.hasRenderFrame) {
              await page.evaluate((timeSec) => window.renderFrame(timeSec), t);
            } else if (frame > 0) {
              const waitMs = startWall + t * 1000 - Date.now();
              if (waitMs > 1) await page.waitForTimeout(waitMs);
            }

            const { data } = await cdp.send('Page.captureScreenshot', {
              format: 'jpeg',
              quality: 92,
              fromSurface: true,
            });
            const buf = Buffer.from(data, 'base64');
            if (!ffmpeg.stdin.write(buf)) {
              await new Promise((res) => ffmpeg.stdin.once('drain', res));
            }
          }

          ffmpeg.stdin.end();
          await ffmpegExit;
          await browser.close();
          console.log(`Done! Saved ${'$'}{args.out}`);
        }

        main().catch((err) => {
          console.error('Render failed:', err);
          process.exit(1);
        });
    """.trimIndent()

    val starterSceneHtml: String = """
        <!DOCTYPE html>
        <html lang="bn">
        <head>
          <meta charset="UTF-8" />
          <title>Shruti Studio Cloud Scene</title>
          <style>
            * { box-sizing: border-box; margin: 0; padding: 0; }
            html, body {
              width: 100%; height: 100%;
              background: #000000; color: #FFFFFF;
              font-family: 'Noto Sans Bengali', sans-serif;
              overflow: hidden;
              display: flex; align-items: center; justify-content: center;
            }
            .stage {
              width: 100%; height: 100%;
              display: flex; flex-direction: column;
              align-items: center; justify-content: center;
              text-align: center; padding: 8%;
              background: radial-gradient(circle at 50% 40%, #2D1052 0%, #000000 72%);
            }
            .ring {
              width: 220px; height: 220px; border-radius: 50%;
              border: 6px solid #A855F7;
              box-shadow: 0 0 60px rgba(168, 85, 247, 0.45), inset 0 0 40px rgba(255, 138, 43, 0.3);
              margin-bottom: 48px;
            }
            h1 { font-size: 64px; font-weight: 700; margin-bottom: 20px; }
            p { font-size: 36px; color: #FF8A2B; line-height: 1.5; }
          </style>
        </head>
        <body>
          <div class="stage">
            <div id="ring" class="ring"></div>
            <h1 id="title">শ্রুতি স্টুডিও ক্লাউড</h1>
            <p id="subtitle">৬০ FPS ভিডিও রেন্ডার সফল!</p>
          </div>
          <script>
            window.TOTAL_DURATION_SEC = 5;
            window.setFrame = function(frame, fps) {
              const t = frame / fps;
              const pulse = 1 + Math.sin(t * Math.PI * 2) * 0.08;
              const fade = Math.min(1, t / 0.6);
              document.getElementById('ring').style.transform = `scale(${'$'}{pulse}) rotate(${'$'}{t * 36}deg)`;
              document.getElementById('title').style.opacity = fade;
              document.getElementById('title').style.transform = `translateY(${'$'}{(1 - fade) * 30}px)`;
              document.getElementById('subtitle').style.opacity = Math.max(0, Math.min(1, (t - 0.3) / 0.6));
            };
            window.setFrame(0, 60);
          </script>
        </body>
        </html>
    """.trimIndent()
}
