package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiAnimationAssistant
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.FirebaseAiArtistProvider
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.FrameData
import com.example.data.model.KeyframeEasing
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import com.example.data.model.SceneTransition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `aiAssistant parses storyboard and palette json`() {
    val storyboardJson = """
        {"summary":"Bouncing ball leap","beats":[
          {"frameNumber":1,"label":"Anticipation","note":"Crouch down"},
          {"frameNumber":99,"label":"Land","note":"Clamp to frame count"}
        ]}
    """.trimIndent()
    val parsedBoard = AiAnimationAssistant.parseStoryboardJson(storyboardJson, maxFrameCount = 8)
    assertEquals("Bouncing ball leap", parsedBoard.summary)
    assertEquals(2, parsedBoard.beats.size)
    assertEquals(1, parsedBoard.beats[0].frameNumber)
    assertEquals(8, parsedBoard.beats[1].frameNumber)

    val paletteJson = """
        {"name":"Neon Rain","moodNote":"Moody cyan and magenta","hexColors":["#0D0D14","#1E2238","#FF1F71","#00D4FF","#F8FAFC"]}
    """.trimIndent()
    val parsedPal = AiAnimationAssistant.parsePaletteJson(paletteJson)
    assertEquals("Neon Rain", parsedPal.name)
    assertEquals(5, parsedPal.colorsArgb.size)
    assertEquals(0xFFFF1F71L, parsedPal.colorsArgb[2])
  }

  @Test
  fun `aiAgent parses multi tool json response`() {
    val json = """
      {
        "reply": "Drew your hero and animated a 10-frame takeoff!",
        "tools": [
          {
            "tool": "DRAW_ARTWORK",
            "layerName": "Hero Mascot",
            "elements": [
              {"shape":"OVAL","colorHex":"#FF1F71","filled":true,"points":[{"x":0.3,"y":0.3},{"x":0.7,"y":0.7}]}
            ]
          },
          {
            "tool": "CREATE_PRODUCTION",
            "layerName": "Takeoff",
            "frameCount": 10,
            "fps": 12,
            "bgHex": "#0A0A14",
            "frames": [
              {"frameIndex":0,"offsetY":0.2,"elements":[{"shape":"TRIANGLE","colorHex":"#00D4FF","filled":true,"points":[{"x":0.4,"y":0.6},{"x":0.6,"y":0.8}]}]},
              {"frameIndex":9,"offsetY":-0.3,"scaleY":1.2,"elements":[{"shape":"TRIANGLE","colorHex":"#00D4FF","filled":true,"points":[{"x":0.4,"y":0.6},{"x":0.6,"y":0.8}]}]}
            ]
          }
        ]
      }
    """.trimIndent()
    val turn = FirebaseAiArtistProvider.parseStepJson(json, "test-model")
    assertTrue(turn.reply.contains("hero"))
    assertEquals(2, turn.toolCalls.size)
    assertEquals(ArtistNativeToolKind.DRAW_ELEMENTS, turn.toolCalls[0].tool)
    assertEquals("Hero Mascot", turn.toolCalls[0].layerName)
    assertEquals(1, turn.toolCalls[0].elements.size)
    assertEquals(ArtistNativeToolKind.CREATE_PRODUCTION, turn.toolCalls[1].tool)
    assertEquals(10, turn.toolCalls[1].frameCount)
    assertEquals(2, turn.toolCalls[1].frames.size)
    assertEquals(1.2f, turn.toolCalls[1].frames[1].scaleY, 0.01f)
  }

  @Test
  fun `serializer round trips multiple independent scenes`() {
    val base = ProjectData(
      title = "Multi Scene Film",
      fps = 12,
      frameCount = 5,
      backgroundColorArgb = 0xFFFFFFFFL,
      layers = listOf(LayerData(name = "Street", frames = List(5) { FrameData() })),
    ).renameScene(0, "Outside")
      .addScene(name = "Room", newFrameCount = 9, newFps = 24, newBackgroundColorArgb = 0xFF14182BL)

    val json = AnimationJsonSerializer.toJson(base)
    val loaded = AnimationJsonSerializer.fromJson(json)
    assertEquals(2, loaded.totalSceneCount)
    assertEquals(1, loaded.activeSceneIndex)
    assertEquals("Room", loaded.activeSceneName)
    assertEquals(9, loaded.frameCount)
    assertEquals(24, loaded.fps)
    assertEquals(0xFF14182BL, loaded.backgroundColorArgb)

    val backToFirst = loaded.switchToScene(0)
    assertEquals("Outside", backToFirst.activeSceneName)
    assertEquals(5, backToFirst.frameCount)
    assertEquals(12, backToFirst.fps)
    assertEquals(0xFFFFFFFFL, backToFirst.backgroundColorArgb)
  }

  @Test
  fun `serializer round trips wave10 transitions easing mix and parentLayerId`() {
    val body = LayerData(id = "parent_body", name = "Body", frames = listOf(FrameData(keyframeEasing = KeyframeEasing.BOUNCE), FrameData()))
    val hand = LayerData(id = "child_hand", name = "Hand", parentLayerId = "parent_body", frames = List(2) { FrameData() })
    val proj = ProjectData(
      title = "Rigged Film",
      fps = 12,
      frameCount = 2,
      layers = listOf(body, hand),
    ).updateSceneTransition(0, SceneTransition.WIPE_LEFT, 6)
      .updateSceneAudioMix(0, fadeInMs = 500L, fadeOutMs = 750L, sfxMasterVolume = 0.6f)

    val loaded = AnimationJsonSerializer.fromJson(AnimationJsonSerializer.toJson(proj))
    assertEquals(SceneTransition.WIPE_LEFT, loaded.transitionOut)
    assertEquals(6, loaded.transitionFrames)
    assertEquals(500L, loaded.audioFadeInMs)
    assertEquals(750L, loaded.audioFadeOutMs)
    assertEquals(0.6f, loaded.sfxMasterVolume, 0.001f)
    assertEquals("parent_body", loaded.layers[1].parentLayerId)
    assertEquals(KeyframeEasing.BOUNCE, loaded.layers[0].frames[0].keyframeEasing)
  }

  @Test
  fun `aiAgent parses add scene and keyframe tool calls`() {
    val json = """
      {
        "reply": "Added Scene 2 with a crossfade and bounce keyframe.",
        "tools": [
          {"tool":"ADD_SCENE","assetName":"Hallway","frameCount":8,"fps":12,"bgHex":"#221E33","transition":"CROSSFADE","durationFrames":4,"copyBg":true},
          {"tool":"ADD_KEYFRAME","startFrame":2,"assetName":"Jump","offsetX":0.15,"offsetY":-0.25,"scaleX":0.9,"scaleY":1.15,"rotationDeg":12,"easing":"BOUNCE"}
        ]
      }
    """.trimIndent()
    val turn = FirebaseAiArtistProvider.parseStepJson(json, "test-model")
    assertEquals(2, turn.toolCalls.size)
    assertEquals(ArtistNativeToolKind.ADD_SCENE, turn.toolCalls[0].tool)
    assertEquals("Hallway", turn.toolCalls[0].assetName)
    assertEquals("CROSSFADE", turn.toolCalls[0].transition)
    assertTrue(turn.toolCalls[0].copyBg)
    assertEquals(ArtistNativeToolKind.ADD_KEYFRAME, turn.toolCalls[1].tool)
    assertEquals(2, turn.toolCalls[1].frameIndex)
    assertEquals("BOUNCE", turn.toolCalls[1].easing)
    assertEquals(12f, turn.toolCalls[1].rotationDeg, 0.01f)
  }

  @Test
  fun `aiAgent parses multi-scene animatic script plan`() {
    val json = """
      {
        "title": "Rainy Robot",
        "logline": "A lone robot shelters a glowing flower.",
        "scenes": [
          {"name":"Alley Rain","narration":"Neon rain falls.","bgHex":"#101628","bgImagePrompt":"rainy neon alley cel shaded","frameCount":10,"fps":12,"transitionOut":"CROSSFADE","keyframeCue":"Robot Walks"},
          {"name":"Flower Glow","narration":"Warm light blooms.","bgHex":"#1A2230","bgImagePrompt":"glowing flower puddle close up","frameCount":8,"fps":12,"transitionOut":"DIP_BLACK","keyframeCue":"Hands Open"}
        ]
      }
    """.trimIndent()
    val plan = FirebaseAiArtistProvider.parseAnimaticPlanJson(json, fallbackIdea = "Rainy Robot")
    assertEquals("Rainy Robot", plan.title)
    assertEquals("A lone robot shelters a glowing flower.", plan.logline)
    assertEquals(2, plan.scenes.size)
    assertEquals("Alley Rain", plan.scenes[0].name)
    assertEquals(10, plan.scenes[0].frameCount)
    assertEquals("CROSSFADE", plan.scenes[0].transitionOut)
    assertEquals("Flower Glow", plan.scenes[1].name)
    assertEquals("DIP_BLACK", plan.scenes[1].transitionOut)
  }
}
