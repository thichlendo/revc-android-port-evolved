#ifndef __GTA_MODMENU_H__
#define __GTA_MODMENU_H__

#include "common.h"

namespace ModMenu
{
	extern bool g_ModGodMode;
	extern bool g_ModInfiniteAmmo;
	extern int8 g_PrefsVietnameseTts;
	extern bool g_WeaponWheelActive;

	void Initialise();
	void Process();

	// Mod menu actions (thread-safe: safe to invoke from JNI UI thread)
	void EnqueueAddMoney(int32 amount);
	void SetGodMode(bool enabled);
	void SetInfiniteAmmo(bool enabled);
	void EnqueueGiveAllWeapons();
	void EnqueueSpawnVehicle(int32 modelId);
	void EnqueueCompleteCurrentMission();
	void EnqueueSwitchMission(int32 missionId);

	// Weapon wheel & HUD weapon controls
	void EnqueueCycleNextWeapon();
	void SetWeaponWheelActive(bool active);
	void EnqueueSelectWeapon(int32 weaponType);
	int GetOwnedWeaponsForWheel(int32 *outWeaponTypes, int32 *outClipAmmo, int32 *outTotalAmmo, int32 *outCurrentIdx, int32 maxSlots);
	void GetWeaponHudNormalizedBounds(float *out4);

	// Vietnamese TTS subtitle bridge
	bool IsVietnameseTtsSpeaking();
	void SetVietnameseTtsSpeaking(bool speaking);
	void OnSubtitleDisplayed(const wchar *msg);
	void OnVietnameseTtsSettingChanged(int8 before, int8 after);
	void StopTtsIfNeeded();
}

#endif // __GTA_MODMENU_H__
