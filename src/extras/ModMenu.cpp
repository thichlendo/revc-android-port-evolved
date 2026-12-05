#include "common.h"
#include "ModMenu.h"

#include "Automobile.h"
#include "Bike.h"
#include "Boat.h"
#include "Camera.h"
#include "CutsceneMgr.h"
#include "DMAudio.h"
#include "Fire.h"
#include "Font.h"
#include "Frontend.h"
#include "GameLogic.h"
#include "Hud.h"
#include "Messages.h"
#include "ModelIndices.h"
#include "ModelInfo.h"
#include "Pad.h"
#include "PathFind.h"
#include "PlayerInfo.h"
#include "PlayerPed.h"
#include "Script.h"
#include "Streaming.h"
#include "Text.h"
#include "Timer.h"
#include "WeaponInfo.h"
#include "WeaponType.h"
#include "World.h"
#include "soundlist.h"

#ifdef ANDROID
#include "JavaWrapper.h"
#endif

#include <atomic>
#include <mutex>
#include <string>

namespace ModMenu
{

bool g_ModGodMode = false;
bool g_ModInfiniteAmmo = false;
int8 g_PrefsVietnameseTts = 1;
bool g_WeaponWheelActive = false;

static std::mutex g_CmdMutex;
static int64 g_PendingAddMoney = 0;
static bool g_PendingGiveAllWeapons = false;
static int32 g_PendingSpawnVehicle = -1;
static bool g_PendingCompleteMission = false;
static int32 g_PendingSwitchMission = -1;
static bool g_PendingCycleWeapon = false;
static int32 g_PendingSelectWeapon = -1;
static bool g_PrevGodMode = false;

static std::atomic<bool> g_TtsSpeaking{false};
static uint32 g_TtsStartMs = 0;
static wchar g_LastSpokenSub[256] = {0};

static void ShowModHelpMsg(const char *utf8Text)
{
	static wchar buf[256];
	AsciiToUnicode(utf8Text, buf);
	CHud::SetHelpMessage(buf, true);
}

static std::string WcharToUtf8(const wchar *src)
{
	std::string out;
	if (!src) return out;
	for (const wchar *p = src; *p != '\0'; ++p) {
		if (*p == '~') {
			++p;
			if (*p == 'n' || *p == 'N')
				out.push_back(' ');
			while (*p != '\0' && *p != '~')
				++p;
			if (*p == '\0') break;
			continue;
		}
		uint16 c = *p;
		if (c < 0x80) {
			out.push_back((char)c);
		} else if (c < 0x800) {
			out.push_back((char)(0xC0 | (c >> 6)));
			out.push_back((char)(0x80 | (c & 0x3F)));
		} else {
			out.push_back((char)(0xE0 | (c >> 12)));
			out.push_back((char)(0x80 | ((c >> 6) & 0x3F)));
			out.push_back((char)(0x80 | (c & 0x3F)));
		}
	}
	return out;
}

void Initialise()
{
	g_ModGodMode = false;
	g_ModInfiniteAmmo = false;
	g_WeaponWheelActive = false;
	g_PrevGodMode = false;
	g_TtsSpeaking.store(false);
	g_LastSpokenSub[0] = '\0';
}

void EnqueueAddMoney(int32 amount)
{
	if (amount <= 0) return;
	std::lock_guard<std::mutex> lk(g_CmdMutex);
	g_PendingAddMoney += amount;
}

void SetGodMode(bool enabled)
{
	g_ModGodMode = enabled;
}

void SetInfiniteAmmo(bool enabled)
{
	g_ModInfiniteAmmo = enabled;
}

void EnqueueGiveAllWeapons()
{
	std::lock_guard<std::mutex> lk(g_CmdMutex);
	g_PendingGiveAllWeapons = true;
}

void EnqueueSpawnVehicle(int32 modelId)
{
	std::lock_guard<std::mutex> lk(g_CmdMutex);
	g_PendingSpawnVehicle = modelId;
}

void EnqueueCompleteCurrentMission()
{
	std::lock_guard<std::mutex> lk(g_CmdMutex);
	g_PendingCompleteMission = true;
}

void EnqueueSwitchMission(int32 missionId)
{
	std::lock_guard<std::mutex> lk(g_CmdMutex);
	g_PendingSwitchMission = missionId;
}

void EnqueueCycleNextWeapon()
{
	std::lock_guard<std::mutex> lk(g_CmdMutex);
	g_PendingCycleWeapon = true;
}

void SetWeaponWheelActive(bool active)
{
	g_WeaponWheelActive = active;
	CTimer::SetTimeScale(active ? 0.25f : 1.0f);
}

void EnqueueSelectWeapon(int32 weaponType)
{
	std::lock_guard<std::mutex> lk(g_CmdMutex);
	g_PendingSelectWeapon = weaponType;
	g_WeaponWheelActive = false;
	CTimer::SetTimeScale(1.0f);
}

int GetOwnedWeaponsForWheel(int32 *outWeaponTypes, int32 *outClipAmmo, int32 *outTotalAmmo, int32 *outCurrentIdx, int32 maxSlots)
{
	CPlayerPed *player = FindPlayerPed();
	if (!player || !outWeaponTypes || !outClipAmmo || !outTotalAmmo || !outCurrentIdx)
		return 0;

	int count = 0;
	*outCurrentIdx = 0;
	for (int slot = 0; slot < TOTAL_WEAPON_SLOTS && count < maxSlots; ++slot) {
		CWeapon &w = player->GetWeapon(slot);
		if (slot != WEAPONSLOT_UNARMED) {
			if (w.m_eWeaponType == WEAPONTYPE_UNARMED)
				continue;
			CWeaponInfo *info = CWeaponInfo::GetWeaponInfo(w.m_eWeaponType);
			if (info && info->m_eWeaponFire != WEAPON_FIRE_MELEE && w.m_nAmmoTotal <= 0)
				continue;
		}
		if (slot == player->m_currentWeapon)
			*outCurrentIdx = count;
		outWeaponTypes[count] = (int32)w.m_eWeaponType;
		outClipAmmo[count] = w.m_nAmmoInClip;
		outTotalAmmo[count] = w.m_nAmmoTotal;
		count++;
	}
	return count;
}

void GetWeaponHudNormalizedBounds(float *out4)
{
	if (!out4) return;
	// Matches CHud::Draw() weapon icon CRect:
	// CRect(SCREEN_SCALE_FROM_RIGHT(99.0f), SCREEN_SCALE_Y(27.0f), SCREEN_SCALE_FROM_RIGHT(35.0f), SCREEN_SCALE_Y(91.0f))
	float w = (float)SCREEN_WIDTH;
	float h = (float)SCREEN_HEIGHT;
	if (w <= 0.0f) w = 1280.0f;
	if (h <= 0.0f) h = 720.0f;
	out4[0] = SCREEN_SCALE_FROM_RIGHT(99.0f) / w;
	out4[1] = SCREEN_SCALE_Y(27.0f) / h;
	out4[2] = SCREEN_SCALE_FROM_RIGHT(35.0f) / w;
	out4[3] = SCREEN_SCALE_Y(91.0f) / h;
}

bool IsVietnameseTtsSpeaking()
{
	if (!g_PrefsVietnameseTts)
		return false;
	if (!g_TtsSpeaking.load())
		return false;
	uint32 now = CTimer::GetTimeInMillisecondsPauseMode();
	if (now > g_TtsStartMs && (now - g_TtsStartMs) > 12000) {
		g_TtsSpeaking.store(false);
		return false;
	}
	return true;
}

void SetVietnameseTtsSpeaking(bool speaking)
{
	g_TtsSpeaking.store(speaking);
	if (speaking)
		g_TtsStartMs = CTimer::GetTimeInMillisecondsPauseMode();
}

void StopTtsIfNeeded()
{
	g_TtsSpeaking.store(false);
	g_LastSpokenSub[0] = '\0';
#ifdef ANDROID
	if (g_pJavaWrapper)
		g_pJavaWrapper->StopVietnameseTts();
#endif
}

void OnVietnameseTtsSettingChanged(int8 before, int8 after)
{
	if (!after) {
		StopTtsIfNeeded();
	}
}

void OnSubtitleDisplayed(const wchar *msg)
{
	if (!g_PrefsVietnameseTts)
		return;
	if (!msg || msg[0] == '\0') {
		g_LastSpokenSub[0] = '\0';
		return;
	}

	bool same = true;
	int i = 0;
	for (; i < 255; ++i) {
		if (msg[i] != g_LastSpokenSub[i]) {
			same = false;
			break;
		}
		if (msg[i] == '\0')
			break;
	}
	if (same) return;

	for (i = 0; i < 255 && msg[i] != '\0'; ++i)
		g_LastSpokenSub[i] = msg[i];
	g_LastSpokenSub[i] = '\0';

	std::string utf8 = WcharToUtf8(msg);
	if (utf8.empty()) return;

#ifdef ANDROID
	if (g_pJavaWrapper) {
		g_TtsSpeaking.store(true);
		g_TtsStartMs = CTimer::GetTimeInMillisecondsPauseMode();
		g_pJavaWrapper->SpeakVietnamese(utf8.c_str());
	}
#endif
}

static void DoGiveAllWeapons(CPlayerPed *player)
{
	static const struct {
		eWeaponType type;
		int32 modelId;
		uint32 ammo;
	} kWeapons[] = {
		{ WEAPONTYPE_KATANA,         MI_KATANA,         1 },
		{ WEAPONTYPE_GRENADE,        MI_GRENADE,        9999 },
		{ WEAPONTYPE_PYTHON,         MI_PYTHON,         9999 },
		{ WEAPONTYPE_SPAS12_SHOTGUN, MI_SPAS12_SHOTGUN, 9999 },
		{ WEAPONTYPE_MP5,            MI_MP5,            9999 },
		{ WEAPONTYPE_M4,             MI_M4,             9999 },
		{ WEAPONTYPE_ROCKETLAUNCHER, MI_ROCKETLAUNCHER, 9999 },
		{ WEAPONTYPE_LASERSCOPE,     MI_LASERSCOPE,     9999 },
	};

	for (size_t i = 0; i < ARRAY_SIZE(kWeapons); ++i)
		CStreaming::RequestModel(kWeapons[i].modelId, STREAMFLAGS_DONT_REMOVE);
	CStreaming::LoadAllRequestedModels(false);

	for (size_t i = 0; i < ARRAY_SIZE(kWeapons); ++i) {
		if (CStreaming::HasModelLoaded(kWeapons[i].modelId)) {
			player->GiveWeapon(kWeapons[i].type, kWeapons[i].ammo, true);
			CStreaming::SetModelIsDeletable(kWeapons[i].modelId);
		}
	}
	ShowModHelpMsg("Đã cấp toàn bộ vũ khí (đạn tối đa)!");
}

static void DoSpawnVehicle(CPlayerPed *player, int32 modelId)
{
	if (modelId < MI_FIRST_VEHICLE || modelId > MI_LAST_VEHICLE) {
		ShowModHelpMsg("ID phương tiện không hợp lệ.");
		return;
	}
	CBaseModelInfo *mi = CModelInfo::GetModelInfo(modelId);
	if (!mi || mi->GetModelType() != MITYPE_VEHICLE) {
		ShowModHelpMsg("Không tìm thấy model phương tiện.");
		return;
	}
	if (CModelInfo::IsHeliModel(modelId) || CModelInfo::IsPlaneModel(modelId)) {
		ShowModHelpMsg("Phương tiện bay NPC không hỗ trợ tự lái.");
		return;
	}

	CStreaming::RequestModel(modelId, STREAMFLAGS_DONT_REMOVE);
	CStreaming::LoadAllRequestedModels(false);
	if (!CStreaming::HasModelLoaded(modelId)) {
		ShowModHelpMsg("Không thể nạp model phương tiện.");
		return;
	}

	CVehicle *veh = nil;
	if (CModelInfo::IsBoatModel(modelId))
		veh = new CBoat(modelId, RANDOM_VEHICLE);
	else if (CModelInfo::IsBikeModel(modelId))
		veh = new CBike(modelId, RANDOM_VEHICLE);
	else
		veh = new CAutomobile(modelId, RANDOM_VEHICLE);

	if (veh) {
		CVector pos = player->GetPosition() + player->GetForward() * 5.5f;
		if (!CModelInfo::IsBoatModel(modelId)) {
			bool foundGround = false;
			float groundZ = CWorld::FindGroundZFor3DCoord(pos.x, pos.y, pos.z + 4.0f, &foundGround);
			if (foundGround)
				pos.z = groundZ + 1.5f;
			else
				pos.z += 1.5f;
		} else {
			pos.z += 1.5f;
		}

		veh->bHasBeenOwnedByPlayer = true;
		veh->SetPosition(pos);
		veh->SetOrientation(0.0f, 0.0f, player->m_fRotationCur + HALFPI);
		veh->SetStatus(STATUS_ABANDONED);
		veh->m_nDoorLock = CARLOCK_UNLOCKED;
		CWorld::Add(veh);
		ShowModHelpMsg("Đã thả xe ngay trước mặt bạn!");
	}

	CStreaming::SetModelIsDeletable(modelId);
	CStreaming::SetModelTxdIsDeletable(modelId);
}

static bool TryFindMissionPassedIp(uint32 &outIp)
{
	const uint32 start = SIZE_MAIN_SCRIPT;
	const uint32 end = SIZE_MAIN_SCRIPT + SIZE_MISSION_SCRIPT;
	for (uint32 ip = start; ip + 10 < end; ++ip) {
		// COMMAND_REGISTER_MISSION_PASSED = 0x031C (little-endian: 0x1C, 0x03)
		if (CTheScripts::ScriptSpace[ip] == 0x1C && CTheScripts::ScriptSpace[ip + 1] == 0x03) {
			bool validKey = true;
			int len = 0;
			for (int k = 0; k < 8; ++k) {
				uint8 ch = CTheScripts::ScriptSpace[ip + 2 + k];
				if (ch == 0) break;
				if (!((ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9') || ch == '_' || (ch >= 'a' && ch <= 'z'))) {
					validKey = false;
					break;
				}
				len++;
			}
			if (validKey && len >= 2) {
				outIp = ip;
				return true;
			}
		}
	}
	return false;
}

static void DoCompleteCurrentMission()
{
	CRunningScript *missionScript = nil;
	for (CRunningScript *s = CTheScripts::pActiveScripts; s != nil; s = s->GetNext()) {
		if (s->m_bIsMissionScript && s->m_bDeatharrestEnabled) {
			missionScript = s;
			break;
		}
	}

	if (!missionScript) {
		ShowModHelpMsg("Hiện không có nhiệm vụ nào đang chạy.");
		return;
	}

	uint32 passedIp = 0;
	if (TryFindMissionPassedIp(passedIp) && missionScript->m_nStackPointer >= 1) {
		// Jump straight to REGISTER_MISSION_PASSED while keeping stack[0] cleanup return
		missionScript->m_nStackPointer = 1;
		missionScript->m_nIp = passedIp;
		missionScript->m_nWakeTime = 0;
		missionScript->m_bDeatharrestExecuted = false;
		CMessages::ClearSmallMessagesOnly();
		ShowModHelpMsg("Đang hoàn thành nhanh nhiệm vụ hiện tại...");
		return;
	}

	// Fallback: run mission cleanup cleanly and show completion banner
	while (missionScript->m_nStackPointer > 0)
		--missionScript->m_nStackPointer;
	missionScript->m_nIp = missionScript->m_anStack[missionScript->m_nStackPointer];
	*(int32 *)&CTheScripts::ScriptSpace[CTheScripts::OnAMissionFlag] = 0;
	missionScript->m_nWakeTime = 0;
	missionScript->m_bDeatharrestExecuted = true;
	while (!missionScript->ProcessOneCommand())
		;
	CMessages::ClearMessages();
	CTheScripts::bAlreadyRunningAMissionScript = false;
	ShowModHelpMsg("Đã hoàn thành nhanh nhiệm vụ!");
}

void Process()
{
	CPlayerPed *player = FindPlayerPed();
	if (!player) return;

	if (g_WeaponWheelActive) {
		CTimer::SetTimeScale(0.25f);
	}

	// God Mode enforcement
	if (g_ModGodMode) {
		float maxHp = (float)CWorld::Players[CWorld::PlayerInFocus].m_nMaxHealth;
		float maxAr = (float)CWorld::Players[CWorld::PlayerInFocus].m_nMaxArmour;
		if (player->m_fHealth < maxHp) player->m_fHealth = maxHp;
		if (player->m_fArmour < maxAr) player->m_fArmour = maxAr;
		player->m_bCanBeDamaged = false;
		if (player->m_pFire)
			player->m_pFire->Extinguish();
		if (CVehicle *veh = FindPlayerVehicle()) {
			veh->m_fHealth = 1000.0f;
			veh->bCanBeDamaged = false;
			veh->ExtinguishCarFire();
		}
	} else if (g_PrevGodMode) {
		player->m_bCanBeDamaged = true;
		if (CVehicle *veh = FindPlayerVehicle())
			veh->bCanBeDamaged = true;
	}
	g_PrevGodMode = g_ModGodMode;

	// Infinite Ammo enforcement
	if (g_ModInfiniteAmmo) {
		for (int slot = 0; slot < TOTAL_WEAPON_SLOTS; ++slot) {
			CWeapon &w = player->GetWeapon(slot);
			if (w.m_eWeaponType == WEAPONTYPE_UNARMED) continue;
			CWeaponInfo *info = CWeaponInfo::GetWeaponInfo(w.m_eWeaponType);
			if (!info || info->m_eWeaponFire == WEAPON_FIRE_MELEE) continue;
			if (info->m_nAmountofAmmunition > 0 && w.m_nAmmoInClip < info->m_nAmountofAmmunition)
				w.m_nAmmoInClip = info->m_nAmountofAmmunition;
			if (w.m_nAmmoTotal < 9999)
				w.m_nAmmoTotal = 9999;
			if (w.m_eWeaponState == WEAPONSTATE_RELOADING || w.m_eWeaponState == WEAPONSTATE_OUT_OF_AMMO)
				w.m_eWeaponState = WEAPONSTATE_READY;
		}
	}

	// Drain pending UI commands safely on game thread
	int64 addMoney = 0;
	bool giveAll = false;
	int32 spawnVeh = -1;
	bool completeMission = false;
	int32 switchMission = -1;
	bool cycleWeapon = false;
	int32 selectWeapon = -1;

	{
		std::lock_guard<std::mutex> lk(g_CmdMutex);
		addMoney = g_PendingAddMoney; g_PendingAddMoney = 0;
		giveAll = g_PendingGiveAllWeapons; g_PendingGiveAllWeapons = false;
		spawnVeh = g_PendingSpawnVehicle; g_PendingSpawnVehicle = -1;
		completeMission = g_PendingCompleteMission; g_PendingCompleteMission = false;
		switchMission = g_PendingSwitchMission; g_PendingSwitchMission = -1;
		cycleWeapon = g_PendingCycleWeapon; g_PendingCycleWeapon = false;
		selectWeapon = g_PendingSelectWeapon; g_PendingSelectWeapon = -1;
	}

	if (addMoney > 0) {
		int64 total = (int64)CWorld::Players[CWorld::PlayerInFocus].m_nMoney + addMoney;
		if (total > 99999999) total = 99999999;
		CWorld::Players[CWorld::PlayerInFocus].m_nMoney = (int32)total;
		ShowModHelpMsg("Đã cộng tiền vào tài khoản!");
	}

	if (giveAll)
		DoGiveAllWeapons(player);

	if (spawnVeh >= 0)
		DoSpawnVehicle(player, spawnVeh);

	if (completeMission)
		DoCompleteCurrentMission();

#ifdef MISSION_SWITCHER
	if (switchMission >= 0) {
		CTheScripts::SwitchToMission(switchMission);
		ShowModHelpMsg("Đã chuyển tới nhiệm vụ đã chọn!");
	}
#endif

	if (selectWeapon >= 0 && selectWeapon < WEAPONTYPE_TOTALWEAPONS) {
		eWeaponType wt = (eWeaponType)selectWeapon;
		CWeaponInfo *info = CWeaponInfo::GetWeaponInfo(wt);
		if (info) {
			int32 slot = info->m_nWeaponSlot;
			if (slot >= 0 && slot < TOTAL_WEAPON_SLOTS && (slot == WEAPONSLOT_UNARMED || player->HasWeaponSlot(slot))) {
				player->RemoveWeaponAnims(player->m_currentWeapon, -1000.0f);
				player->MakeChangesForNewWeapon(slot);
			}
		}
	} else if (cycleWeapon) {
		int32 cur = player->m_currentWeapon;
		int32 nextSlot = WEAPONSLOT_UNARMED;
		for (int step = 1; step <= TOTAL_WEAPON_SLOTS; ++step) {
			int32 cand = (cur + step) % TOTAL_WEAPON_SLOTS;
			if (cand == WEAPONSLOT_UNARMED || (player->HasWeaponSlot(cand) && player->GetWeapon(cand).HasWeaponAmmoToBeUsed())) {
				nextSlot = cand;
				break;
			}
		}
		if (nextSlot != cur) {
			player->RemoveWeaponAnims(player->m_currentWeapon, -1000.0f);
			player->MakeChangesForNewWeapon(nextSlot);
		}
	}
}

} // namespace ModMenu
