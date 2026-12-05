//
// JNI bridge for the on-screen virtual gamepad (TouchControlsView.java).
// Just stores whatever the UI thread last reported; CaptureTouchPad() in
// skel/sdl2/sdl2.cpp reads it once per frame on the game thread.
//

#if defined ANDROID

#include <jni.h>
#include "AndroidMain.h"
#include "TouchControls.h"
#include "Frontend.h"
#include "PlayerPed.h"
#include "PlayerInfo.h"
#include "CutsceneMgr.h"
#include "General.h"
#include "ModMenu.h"

TouchPadState g_TouchState = {};

// Keep in sync with TouchControlsView.BTN_* constants.
enum {
	BTN_CIRCLE = 0,
	BTN_CROSS,
	BTN_SQUARE,
	BTN_TRIANGLE,
	BTN_L1,
	BTN_R1,
	BTN_L2,
	BTN_R2,
	BTN_SELECT,
	BTN_START,
	BTN_L3,
	BTN_R3,
	BTN_DPAD_UP,
	BTN_DPAD_DOWN,
	BTN_DPAD_LEFT,
	BTN_DPAD_RIGHT,
};

JAVA_WRAPPER Java_com_revc_game_TouchControlsView_nativeSetStick(JNIEnv *env, jobject obj, jint stick, jfloat x, jfloat y)
{
	if (stick == 0) {
		g_TouchState.leftX = x;
		g_TouchState.leftY = y;
	} else {
		g_TouchState.rightX = x;
		g_TouchState.rightY = y;
	}
}

JAVA_WRAPPER Java_com_revc_game_TouchControlsView_nativeSetMenuMouse(JNIEnv *env, jobject obj, jfloat x, jfloat y, jboolean down)
{
	g_TouchState.menuMouseX = x;
	g_TouchState.menuMouseY = y;
	g_TouchState.menuMouseDown = down;
}

JAVA_WRAPPER Java_com_revc_game_TouchControlsView_nativeSetButton(JNIEnv *env, jobject obj, jint button, jboolean pressed)
{
	switch (button) {
		case BTN_CIRCLE:      g_TouchState.circle = pressed; break;
		case BTN_CROSS:       g_TouchState.cross = pressed; break;
		case BTN_SQUARE:      g_TouchState.square = pressed; break;
		case BTN_TRIANGLE:    g_TouchState.triangle = pressed; break;
		case BTN_L1:          g_TouchState.leftShoulder1 = pressed; break;
		case BTN_R1:          g_TouchState.rightShoulder1 = pressed; break;
		case BTN_L2:          g_TouchState.leftShoulder2 = pressed; break;
		case BTN_R2:          g_TouchState.rightShoulder2 = pressed; break;
		case BTN_SELECT:      g_TouchState.select = pressed; break;
		case BTN_START:       g_TouchState.start = pressed; break;
		case BTN_L3:          g_TouchState.leftStickClick = pressed; break;
		case BTN_R3:          g_TouchState.rightStickClick = pressed; break;
		case BTN_DPAD_UP:     g_TouchState.dpadUp = pressed; break;
		case BTN_DPAD_DOWN:   g_TouchState.dpadDown = pressed; break;
		case BTN_DPAD_LEFT:   g_TouchState.dpadLeft = pressed; break;
		case BTN_DPAD_RIGHT:  g_TouchState.dpadRight = pressed; break;
		default: break;
	}
}

// The SALTAR button calls this directly instead of simulating a Cross press.
// CCutsceneMgr::Update()'s own skip check additionally requires
// TheCamera.Cams[...].Mode == CCam::MODE_FLYBY and ms_cutsceneLoadStatus ==
// CUTSCENE_LOADING_0 to even look at input that frame, on top of routing
// through CPad's OldState/NewState edge detection -- too many ways for a
// synthetic press to land on the wrong frame and be missed. Call the actual
// skip function ourselves; the only thing worth preserving from that check
// is not skipping the finale, which is deliberately not skippable.
extern "C" JNIEXPORT void JNICALL
Java_com_revc_game_TouchControlsView_nativeSkipCutscene(JNIEnv *env, jobject obj)
{
	if (!CCutsceneMgr::IsRunning())
		return;
	if (!CGeneral::faststricmp(CCutsceneMgr::GetCutsceneName(), "finale"))
		return; // faststricmp returns false when the strings match

	CCutsceneMgr::FinishCutscene();
	ModMenu::StopTtsIfNeeded();
}

// 0 = frontend/menu, 1 = on foot, 2 = in a vehicle, 3 = cutscene playing.
// Polled from Java on a timer to decide which touch layout to show.
extern "C" JNIEXPORT jint JNICALL
Java_com_revc_game_TouchControlsView_nativeGetGameContext(JNIEnv *env, jobject obj)
{
	if (FrontEndMenuManager.GetIsMenuActive())
		return 0;

	// Cutscenes take control away from the player entirely; showing movement/
	// action buttons during one is just confusing. CCutsceneMgr::Update()
	// already skips on CPad::GetPad(0)->GetCrossJustDown() (or Start during
	// the intro) -- we just need a big, obvious button wired to the same
	// Cross press.
	if (CCutsceneMgr::IsRunning())
		return 3;

	CPlayerPed *player = FindPlayerPed();
	if (player != nullptr && player->InVehicle())
		return 2;

	return 1;
}

// --- Vietnamese TTS JNI callback ---
extern "C" JNIEXPORT void JNICALL
Java_com_revc_game_GameActivity_nativeSetTtsSpeaking(JNIEnv *env, jclass cls, jboolean speaking)
{
	ModMenu::SetVietnameseTtsSpeaking(speaking == JNI_TRUE);
}

// --- Secret 4-tap Mod Menu JNI bridges ---
extern "C" JNIEXPORT void JNICALL
Java_com_revc_game_ModMenuOverlay_nativeAddMoney(JNIEnv *env, jclass cls, jint amount)
{
	ModMenu::EnqueueAddMoney((int32)amount);
}

extern "C" JNIEXPORT void JNICALL
Java_com_revc_game_ModMenuOverlay_nativeSetGodMode(JNIEnv *env, jclass cls, jboolean enabled)
{
	ModMenu::SetGodMode(enabled == JNI_TRUE);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_revc_game_ModMenuOverlay_nativeGetGodMode(JNIEnv *env, jclass cls)
{
	return ModMenu::g_ModGodMode ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_revc_game_ModMenuOverlay_nativeSetInfiniteAmmo(JNIEnv *env, jclass cls, jboolean enabled)
{
	ModMenu::SetInfiniteAmmo(enabled == JNI_TRUE);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_revc_game_ModMenuOverlay_nativeGetInfiniteAmmo(JNIEnv *env, jclass cls)
{
	return ModMenu::g_ModInfiniteAmmo ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_revc_game_ModMenuOverlay_nativeGiveAllWeapons(JNIEnv *env, jclass cls)
{
	ModMenu::EnqueueGiveAllWeapons();
}

extern "C" JNIEXPORT void JNICALL
Java_com_revc_game_ModMenuOverlay_nativeSpawnVehicle(JNIEnv *env, jclass cls, jint modelId)
{
	ModMenu::EnqueueSpawnVehicle((int32)modelId);
}

extern "C" JNIEXPORT void JNICALL
Java_com_revc_game_ModMenuOverlay_nativeCompleteCurrentMission(JNIEnv *env, jclass cls)
{
	ModMenu::EnqueueCompleteCurrentMission();
}

extern "C" JNIEXPORT void JNICALL
Java_com_revc_game_ModMenuOverlay_nativeSwitchMission(JNIEnv *env, jclass cls, jint missionId)
{
	ModMenu::EnqueueSwitchMission((int32)missionId);
}

// --- GTA V Weapon Wheel & Slow-Motion JNI bridges ---
extern "C" JNIEXPORT void JNICALL
Java_com_revc_game_TouchControlsView_nativeCycleNextWeapon(JNIEnv *env, jobject obj)
{
	ModMenu::EnqueueCycleNextWeapon();
}

extern "C" JNIEXPORT void JNICALL
Java_com_revc_game_TouchControlsView_nativeSetWeaponWheelActive(JNIEnv *env, jobject obj, jboolean active)
{
	ModMenu::SetWeaponWheelActive(active == JNI_TRUE);
}

extern "C" JNIEXPORT void JNICALL
Java_com_revc_game_TouchControlsView_nativeSelectWeapon(JNIEnv *env, jobject obj, jint weaponType)
{
	ModMenu::EnqueueSelectWeapon((int32)weaponType);
}

extern "C" JNIEXPORT jintArray JNICALL
Java_com_revc_game_TouchControlsView_nativeGetOwnedWeapons(JNIEnv *env, jobject obj)
{
	// Format: [count, currentIdx, (type, clip, total) * count]
	const int MAX_SLOTS = 12;
	int32 types[MAX_SLOTS];
	int32 clips[MAX_SLOTS];
	int32 totals[MAX_SLOTS];
	int32 curIdx = 0;
	int count = ModMenu::GetOwnedWeaponsForWheel(types, clips, totals, &curIdx, MAX_SLOTS);

	int len = 2 + count * 3;
	jint buf[2 + MAX_SLOTS * 3];
	buf[0] = count;
	buf[1] = curIdx;
	for (int i = 0; i < count; ++i) {
		buf[2 + i * 3 + 0] = types[i];
		buf[2 + i * 3 + 1] = clips[i];
		buf[2 + i * 3 + 2] = totals[i];
	}
	jintArray arr = env->NewIntArray(len);
	if (arr) env->SetIntArrayRegion(arr, 0, len, buf);
	return arr;
}

extern "C" JNIEXPORT void JNICALL
Java_com_revc_game_TouchControlsView_nativeGetWeaponHudBounds(JNIEnv *env, jobject obj, jfloatArray outBounds)
{
	if (!outBounds || env->GetArrayLength(outBounds) < 4) return;
	float b[4];
	ModMenu::GetWeaponHudNormalizedBounds(b);
	env->SetFloatArrayRegion(outBounds, 0, 4, b);
}

#endif
