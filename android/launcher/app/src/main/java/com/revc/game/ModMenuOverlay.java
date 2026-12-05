package com.revc.game;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Menu Mod Tiếng Việt (mở/đóng bằng 4 chạm 1 ngón liên tiếp trong 600ms).
 * Toàn bộ thao tác game được đẩy sang C++ qua JNI và chạy an toàn trên main loop.
 */
public class ModMenuOverlay extends FrameLayout {

    private static native void nativeAddMoney(int amount);
    private static native void nativeSetGodMode(boolean enabled);
    private static native boolean nativeGetGodMode();
    private static native void nativeSetInfiniteAmmo(boolean enabled);
    private static native boolean nativeGetInfiniteAmmo();
    private static native void nativeGiveAllWeapons();
    private static native void nativeSpawnVehicle(int modelId);
    private static native void nativeCompleteCurrentMission();
    private static native void nativeSwitchMission(int missionId);

    private final LinearLayout panelCard;
    private final LinearLayout contentContainer;
    private final Button tabUtilsBtn, tabVehiclesBtn, tabMissionsBtn;
    private int activeTab = 0;

    private static final int COL_PANEL_BG = 0xEE141124;
    private static final int COL_CARD_BG = 0xFF211C3A;
    private static final int COL_ACCENT = 0xFFFF4D94;
    private static final int COL_CYAN = 0xFF00E5FF;
    private static final int COL_GOLD = 0xFFFFD54F;
    private static final int COL_TEXT = 0xFFFFFFFF;
    private static final int COL_SUBTEXT = 0xFFB8B5D1;

    private static final class VehicleEntry {
        final int id;
        final String name;
        VehicleEntry(int id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private static final class VehicleGroup {
        final String title;
        final VehicleEntry[] items;
        VehicleGroup(String title, VehicleEntry[] items) {
            this.title = title;
            this.items = items;
        }
    }

    // Đầy đủ 107 phương tiện GTA: Vice City (ID 130 -> 236)
    private static final VehicleGroup[] VEHICLE_GROUPS = new VehicleGroup[]{
            new VehicleGroup("Siêu xe & Xe thể thao", new VehicleEntry[]{
                    new VehicleEntry(141, "Infernus (Siêu xe)"),
                    new VehicleEntry(145, "Cheetah (Siêu xe)"),
                    new VehicleEntry(159, "Banshee (Thể thao)"),
                    new VehicleEntry(132, "Stinger (Mui trần)"),
                    new VehicleEntry(210, "Comet (Thể thao)"),
                    new VehicleEntry(211, "Deluxo (Cổ điển)"),
                    new VehicleEntry(207, "Phoenix (Cơ bắp)"),
                    new VehicleEntry(206, "Sabre Turbo (Đua)"),
                    new VehicleEntry(205, "Sabre"),
                    new VehicleEntry(224, "Hotring Racer (Xe đua)"),
                    new VehicleEntry(232, "Hotring Racer A"),
                    new VehicleEntry(233, "Hotring Racer B"),
                    new VehicleEntry(234, "Bloodring Banger A"),
                    new VehicleEntry(235, "Bloodring Banger B"),
                    new VehicleEntry(169, "Stallion"),
                    new VehicleEntry(226, "Blista Compact"),
                    new VehicleEntry(174, "Sentinel XS"),
                    new VehicleEntry(164, "Cuban Hermes"),
                    new VehicleEntry(201, "Love Fist Limo"),
                    new VehicleEntry(139, "Stretch (Limousine)"),
                    new VehicleEntry(154, "BF Injection (Địa hình)"),
                    new VehicleEntry(225, "Sandking (Quái vật 4x4)"),
            }),
            new VehicleGroup("Xe máy", new VehicleEntry[]{
                    new VehicleEntry(191, "PCJ-600 (Mô tô)"),
                    new VehicleEntry(193, "Freeway (Phân khối lớn)"),
                    new VehicleEntry(166, "Angel (Mô tô băng đảng)"),
                    new VehicleEntry(198, "Sanchez (Cào cào)"),
                    new VehicleEntry(192, "Faggio (Tay ga)"),
                    new VehicleEntry(178, "Pizza Boy (Giao pizza)"),
            }),
            new VehicleGroup("Trực thăng, Thủy phi cơ & RC", new VehicleEntry[]{
                    new VehicleEntry(155, "Hunter (Trực thăng chiến đấu)"),
                    new VehicleEntry(217, "Maverick (Trực thăng)"),
                    new VehicleEntry(218, "VCN Maverick (Trực thăng tin tức)"),
                    new VehicleEntry(227, "Police Maverick (Trực thăng CS)"),
                    new VehicleEntry(199, "Sparrow (Trực thăng nhỏ)"),
                    new VehicleEntry(177, "Sea Sparrow (Trực thăng đáp nước)"),
                    new VehicleEntry(190, "Skimmer (Thủy phi cơ)"),
                    new VehicleEntry(194, "RC Baron (Máy bay RC)"),
                    new VehicleEntry(195, "RC Raider (Trực thăng RC)"),
                    new VehicleEntry(231, "RC Goblin (Trực thăng RC)"),
                    new VehicleEntry(171, "RC Bandit (Xe đua RC)"),
                    new VehicleEntry(165, "Chopper [Bay NPC]"),
                    new VehicleEntry(180, "Airtrain [Máy bay NPC]"),
                    new VehicleEntry(181, "DeadDodo [Bay NPC]"),
            }),
            new VehicleGroup("Tàu thuyền", new VehicleEntry[]{
                    new VehicleEntry(176, "Squalo (Ca nô siêu tốc)"),
                    new VehicleEntry(223, "Jetmax (Tàu cao tốc)"),
                    new VehicleEntry(182, "Speeder (Xuồng máy)"),
                    new VehicleEntry(184, "Tropic (Du thuyền)"),
                    new VehicleEntry(214, "Marquis (Thuyền buồm)"),
                    new VehicleEntry(183, "Reefer (Tàu cá)"),
                    new VehicleEntry(203, "Dinghy (Xuồng cao su)"),
                    new VehicleEntry(202, "Coastguard (Cảnh sát biển)"),
                    new VehicleEntry(136, "Rio (Du thuyền nhỏ)"),
                    new VehicleEntry(160, "Predator (Ca nô cảnh sát)"),
            }),
            new VehicleGroup("Cảnh sát, Quân đội & Cấp cứu", new VehicleEntry[]{
                    new VehicleEntry(162, "Rhino (Xe tăng)"),
                    new VehicleEntry(163, "Barracks OL (Xe tải quân đội)"),
                    new VehicleEntry(200, "Patriot (Hummer quân sự)"),
                    new VehicleEntry(156, "Police (Xe cảnh sát)"),
                    new VehicleEntry(236, "VCPD Cheetah (Siêu xe CS chìm)"),
                    new VehicleEntry(157, "Enforcer (Xe bọc thép SWAT)"),
                    new VehicleEntry(147, "FBI Washington"),
                    new VehicleEntry(220, "FBI Rancher"),
                    new VehicleEntry(158, "Securicar (Xe chở tiền)"),
                    new VehicleEntry(137, "Firetruck (Xe cứu hỏa)"),
                    new VehicleEntry(146, "Ambulance (Xe cứu thương)"),
            }),
            new VehicleGroup("Xe phổ thông, Taxi & Xe tải", new VehicleEntry[]{
                    new VehicleEntry(175, "Admiral"),
                    new VehicleEntry(135, "Sentinel"),
                    new VehicleEntry(151, "Washington"),
                    new VehicleEntry(197, "Oceanic"),
                    new VehicleEntry(196, "Glendale"),
                    new VehicleEntry(204, "Hermes"),
                    new VehicleEntry(142, "Voodoo"),
                    new VehicleEntry(221, "Virgo"),
                    new VehicleEntry(222, "Greenwood"),
                    new VehicleEntry(149, "Esperanto"),
                    new VehicleEntry(131, "Idaho"),
                    new VehicleEntry(140, "Manana"),
                    new VehicleEntry(134, "Perennial"),
                    new VehicleEntry(209, "Regina"),
                    new VehicleEntry(172, "Romero's Hearse (Xe tang)"),
                    new VehicleEntry(150, "Taxi"),
                    new VehicleEntry(168, "Cabbie (Taxi cổ)"),
                    new VehicleEntry(216, "Kaufman Cab"),
                    new VehicleEntry(188, "Zebra Cab"),
                    new VehicleEntry(130, "Landstalker (SUV)"),
                    new VehicleEntry(219, "Rancher (SUV)"),
                    new VehicleEntry(230, "Mesa Grande"),
                    new VehicleEntry(148, "Moonbeam"),
                    new VehicleEntry(152, "Bobcat (Bán tải)"),
                    new VehicleEntry(208, "Walton (Bán tải cổ)"),
                    new VehicleEntry(143, "Pony (Xe Van)"),
                    new VehicleEntry(170, "Rumpo (Xe Van)"),
                    new VehicleEntry(212, "Burrito (Xe Van)"),
                    new VehicleEntry(179, "Gang Burrito"),
                    new VehicleEntry(189, "Top Fun (Xe RC)"),
                    new VehicleEntry(213, "Spand Express"),
                    new VehicleEntry(228, "Boxville"),
                    new VehicleEntry(229, "Benson"),
                    new VehicleEntry(144, "Mule"),
                    new VehicleEntry(186, "Yankee"),
                    new VehicleEntry(185, "Flatbed"),
                    new VehicleEntry(133, "Linerunner (Đầu kéo)"),
                    new VehicleEntry(173, "Packer (Xe chở xe)"),
                    new VehicleEntry(138, "Trashmaster (Xe chở rác)"),
                    new VehicleEntry(161, "Bus (Xe buýt)"),
                    new VehicleEntry(167, "Coach (Xe khách)"),
                    new VehicleEntry(153, "Mr. Whoopee (Xe bán kem)"),
                    new VehicleEntry(187, "Caddy (Xe sân golf)"),
                    new VehicleEntry(215, "Baggage Handler (Xe sân bay)"),
            }),
    };

    private static final class MissionEntry {
        final int id;
        final String name;
        MissionEntry(int id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private static final class MissionGroup {
        final String title;
        final MissionEntry[] items;
        MissionGroup(String title, MissionEntry[] items) {
            this.title = title;
            this.items = items;
        }
    }

    // Khớp chính xác chỉ số CTheScripts::MultiScriptArray (0..96) trong src/core/re3.cpp
    private static final MissionGroup[] MISSION_GROUPS = new MissionGroup[]{
            new MissionGroup("Nhiệm vụ Cốt truyện chính", new MissionEntry[]{
                    new MissionEntry(1, "Mở đầu (Intro)"),
                    new MissionEntry(2, "Người Bạn Cũ (An Old Friend)"),
                    new MissionEntry(3, "Bữa Tiệc Trên Du Thuyền (The Party)"),
                    new MissionEntry(4, "Chạm Trán Ngoài Hẻm (Back Alley Brawl)"),
                    new MissionEntry(5, "Dằn Mặt Bồi Thẩm Đoàn (Jury Fury)"),
                    new MissionEntry(6, "Cuộc Bạo Loạn (Riot)"),
                    new MissionEntry(7, "Kẻ Phản Bội (Treacherous Swine)"),
                    new MissionEntry(8, "Đấu Súng Trong Trung Tâm (Mall Shootout)"),
                    new MissionEntry(9, "Thiên Thần Hộ Mệnh (Guardian Angels)"),
                    new MissionEntry(10, "Rõ, Thưa Ngài! (Sir, Yes Sir!)"),
                    new MissionEntry(11, "Tất Cả Lên Boong! (All Hands On Deck!)"),
                    new MissionEntry(12, "Cuộc Rượt Đuổi (The Chase)"),
                    new MissionEntry(13, "Phnom Penh '86"),
                    new MissionEntry(14, "Con Tàu Nhanh Nhất (The Fastest Boat)"),
                    new MissionEntry(15, "Cung Và Cầu (Supply & Demand)"),
                    new MissionEntry(16, "Xử Đẹp Diaz (Rub Out)"),
                    new MissionEntry(17, "Giải Cứu Lance (Death Row)"),
                    new MissionEntry(31, "Dằn Mặt Bảo Kê (Shakedown)"),
                    new MissionEntry(32, "Hỗn Chiến Quán Bar (Bar Brawl)"),
                    new MissionEntry(33, "Đánh Bom Quán Cà Phê (Cop Land)"),
                    new MissionEntry(51, "Thu Phí Kẻ Thu Tiền (Cap the Collector)"),
                    new MissionEntry(52, "Giữ Bạn Bè Thật Gần... (Keep Your Friends Close...)"),
            }),
            new MissionGroup("Nhiệm vụ Băng đảng & Nhân vật phụ", new MissionEntry[]{
                    new MissionEntry(18, "Cú Đánh Sân Golf (Four Iron)"),
                    new MissionEntry(19, "Chuyên Gia Phá Dỡ (Demolition Man)"),
                    new MissionEntry(20, "Phi Vụ Hai Mang (Two Bit Hit)"),
                    new MissionEntry(25, "Kẻ Buôn Súng (Gun Runner)"),
                    new MissionEntry(26, "Boomshine Saigon"),
                    new MissionEntry(53, "Bánh Xe Thép (Alloy Wheels of Steel)"),
                    new MissionEntry(54, "Gây Rối Cảnh Sát (Messing with the Man)"),
                    new MissionEntry(55, "Bị Trói Chặt (Hog Tied)"),
                    new MissionEntry(56, "Thử Thách Xuồng Cao Tốc (Stunt Boat Challenge)"),
                    new MissionEntry(57, "Lính Cảm Tử (Cannon Fodder)"),
                    new MissionEntry(58, "Hải Chiến (Naval Engagement)"),
                    new MissionEntry(59, "Con Ngựa Thành Trojan (Trojan Voodoo)"),
                    new MissionEntry(60, "Hỗn Chiến Bột Ma Thuật (Juju Scramble)"),
                    new MissionEntry(61, "Trận Mưa Bom! (Bombs Away!)"),
                    new MissionEntry(62, "Đòn Bẩn (Dirty Lickin's)"),
                    new MissionEntry(63, "Thuốc Kích Tình (Love Juice)"),
                    new MissionEntry(64, "Tên Sát Nhân Tâm Thần (Psycho Killer)"),
                    new MissionEntry(65, "Chuyến Lưu Diễn Bom Hẹn Giờ (Publicity Tour)"),
                    new MissionEntry(66, "Trường Bắn (Weapon Range)"),
            }),
            new MissionGroup("Nhiệm vụ Tài sản (Assets)", new MissionEntry[]{
                    new MissionEntry(21, "Không Lối Thoát? (No Escape?)"),
                    new MissionEntry(22, "Tay Súng Cừ Khôi (The Shootist)"),
                    new MissionEntry(23, "Tay Lái Lụa (The Driver)"),
                    new MissionEntry(24, "Phi Vụ Thế Kỷ (The Job)"),
                    new MissionEntry(27, "Tuyển Diễn Viên (Recruitment Drive)"),
                    new MissionEntry(28, "Rải Tờ Rơi Thủy Phi Cơ (Dildo Dodo)"),
                    new MissionEntry(29, "Bức Ảnh Của Martha (Martha's Mug Shot)"),
                    new MissionEntry(30, "Điểm Nhấn G-Spotlight (G-spotlight)"),
                    new MissionEntry(34, "Khai Thác Thông Tin (Spilling the Beans)"),
                    new MissionEntry(35, "Chặn Người Đưa Tin (Hit the Courier)"),
                    new MissionEntry(72, "Khách V.I.P. (V.I.P.)"),
                    new MissionEntry(73, "Đối Thủ Thân Thiện (Friendly Rivalry)"),
                    new MissionEntry(74, "Đại Chiến Taxi (Cabmaggedon)"),
                    new MissionEntry(83, "Phân Phối Kem (Distribution)"),
                    new MissionEntry(96, "Checkpoint Charlie (Xưởng Tàu)"),
            }),
            new MissionGroup("Mua Tài sản & Nhà an toàn", new MissionEntry[]{
                    new MissionEntry(36, "Mua Xưởng In (Printworks)"),
                    new MissionEntry(37, "Mua Showroom Xe Sunshine Autos"),
                    new MissionEntry(38, "Mua Phim Trường Interglobal Films"),
                    new MissionEntry(39, "Mua Hãng Kem Cherry Popper"),
                    new MissionEntry(40, "Mua Hãng Taxi Kaufman Cabs"),
                    new MissionEntry(41, "Mua Câu Lạc Bộ Malibu Club"),
                    new MissionEntry(42, "Mua Xưởng Tàu (The Boatyard)"),
                    new MissionEntry(43, "Mua Câu Lạc Bộ Pole Position"),
                    new MissionEntry(44, "Mua Nhà El Swanko Casa"),
                    new MissionEntry(45, "Mua Căn Hộ Links View"),
                    new MissionEntry(46, "Mua Chung Cư Hyman Condo"),
                    new MissionEntry(47, "Mua Căn Hộ Ocean Heights"),
                    new MissionEntry(48, "Mua Nhà 1102 Washington St"),
                    new MissionEntry(49, "Mua Nhà Vice Point"),
                    new MissionEntry(50, "Mua Nhà Skumole Shack"),
            }),
            new MissionGroup("Ám sát (Payphone) & Nhiệm vụ phụ", new MissionEntry[]{
                    new MissionEntry(67, "Ám sát 1: Road Kill"),
                    new MissionEntry(68, "Ám sát 2: Waste the Wife"),
                    new MissionEntry(69, "Ám sát 3: Autocide"),
                    new MissionEntry(70, "Ám sát 4: Check Out at the Check In"),
                    new MissionEntry(71, "Ám sát 5: Loose Ends"),
                    new MissionEntry(75, "Lái Taxi (TAXI DRIVER)"),
                    new MissionEntry(76, "Cấp cứu (PARAMEDIC)"),
                    new MissionEntry(77, "Cứu hỏa (FIREFIGHTER)"),
                    new MissionEntry(78, "Cảnh sát (VIGILANTE)"),
                    new MissionEntry(79, "Đua xe Hotring"),
                    new MissionEntry(80, "Đấu trường Bloodring"),
                    new MissionEntry(81, "Đua địa hình Dirtring"),
                    new MissionEntry(82, "Đua xe đường phố Sunshine Autos"),
                    new MissionEntry(84, "Bay trực thăng Downtown"),
                    new MissionEntry(85, "Bay trực thăng Ocean Beach"),
                    new MissionEntry(86, "Bay trực thăng Vice Point"),
                    new MissionEntry(87, "Bay trực thăng Little Haiti"),
                    new MissionEntry(88, "Trial by Dirt"),
                    new MissionEntry(89, "Test Track"),
                    new MissionEntry(90, "PCJ Playground"),
                    new MissionEntry(91, "Cone Crazy"),
                    new MissionEntry(92, "Giao Pizza (PIZZA BOY)"),
                    new MissionEntry(93, "RC Raider Pickup"),
                    new MissionEntry(94, "Đua xe RC Bandit"),
                    new MissionEntry(95, "Đua máy bay RC Baron"),
            }),
    };

    public ModMenuOverlay(Context context) {
        super(context);
        setVisibility(GONE);
        setBackgroundColor(0x99000000);
        setClickable(true);
        setFocusable(true);

        // Chạm ra vùng tối bên ngoài để đóng
        setOnClickListener(v -> close());

        panelCard = new LinearLayout(context);
        panelCard.setOrientation(LinearLayout.VERTICAL);
        panelCard.setClickable(true);
        panelCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable panelBg = new GradientDrawable();
        panelBg.setColor(COL_PANEL_BG);
        panelBg.setCornerRadius(dp(16));
        panelBg.setStroke(dp(2), COL_ACCENT);
        panelCard.setBackground(panelBg);

        int maxW = (int) (getResources().getDisplayMetrics().widthPixels * 0.78f);
        int maxH = (int) (getResources().getDisplayMetrics().heightPixels * 0.86f);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(maxW, maxH);
        lp.gravity = Gravity.CENTER;
        addView(panelCard, lp);

        // Header
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, dp(10));

        TextView title = new TextView(context);
        title.setText("MENU MOD - VICE CITY VIỆT HÓA");
        title.setTextColor(COL_CYAN);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        header.addView(title, titleLp);

        Button closeBtn = makeActionButton(context, "✕ ĐÓNG", 0xFFB71C1C);
        closeBtn.setOnClickListener(v -> close());
        header.addView(closeBtn);
        panelCard.addView(header);

        // Tabs
        LinearLayout tabsRow = new LinearLayout(context);
        tabsRow.setOrientation(LinearLayout.HORIZONTAL);
        tabsRow.setPadding(0, 0, 0, dp(10));
        tabUtilsBtn = makeTabButton(context, "Tiện ích & Cheats", 0);
        tabVehiclesBtn = makeTabButton(context, "Gọi xe (107 xe)", 1);
        tabMissionsBtn = makeTabButton(context, "Tua nhiệm vụ", 2);
        LinearLayout.LayoutParams tabLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tabLp.setMargins(dp(4), 0, dp(4), 0);
        tabsRow.addView(tabUtilsBtn, tabLp);
        tabsRow.addView(tabVehiclesBtn, new LinearLayout.LayoutParams(tabLp));
        tabsRow.addView(tabMissionsBtn, new LinearLayout.LayoutParams(tabLp));
        panelCard.addView(tabsRow);

        ScrollView scrollView = new ScrollView(context);
        scrollView.setFillViewport(true);
        contentContainer = new LinearLayout(context);
        contentContainer.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(contentContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        panelCard.addView(scrollView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        renderActiveTab();
    }

    public boolean isMenuOpen() {
        return getVisibility() == VISIBLE;
    }

    public boolean isInsidePanel(float rawX, float rawY) {
        if (!isMenuOpen()) return false;
        int[] loc = new int[2];
        panelCard.getLocationOnScreen(loc);
        return rawX >= loc[0] && rawX <= loc[0] + panelCard.getWidth()
                && rawY >= loc[1] && rawY <= loc[1] + panelCard.getHeight();
    }

    public void open() {
        setVisibility(VISIBLE);
        bringToFront();
        renderActiveTab();
    }

    public void close() {
        InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(getWindowToken(), 0);
        setVisibility(GONE);
    }

    public void toggle() {
        if (isMenuOpen()) close();
        else open();
    }

    private Button makeTabButton(Context ctx, String text, int tabIndex) {
        Button btn = new Button(ctx);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        btn.setPadding(dp(8), dp(8), dp(8), dp(8));
        btn.setOnClickListener(v -> {
            activeTab = tabIndex;
            renderActiveTab();
        });
        return btn;
    }

    private void updateTabStyles() {
        Button[] tabs = {tabUtilsBtn, tabVehiclesBtn, tabMissionsBtn};
        for (int i = 0; i < tabs.length; i++) {
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(8));
            if (i == activeTab) {
                bg.setColor(COL_ACCENT);
                tabs[i].setTextColor(Color.WHITE);
            } else {
                bg.setColor(COL_CARD_BG);
                bg.setStroke(dp(1), 0xFF4A446E);
                tabs[i].setTextColor(COL_SUBTEXT);
            }
            tabs[i].setBackground(bg);
        }
    }

    private void renderActiveTab() {
        updateTabStyles();
        contentContainer.removeAllViews();
        switch (activeTab) {
            case 0:
                buildUtilsTab(getContext());
                break;
            case 1:
                buildVehiclesTab(getContext());
                break;
            case 2:
                buildMissionsTab(getContext());
                break;
        }
    }

    private void buildUtilsTab(Context ctx) {
        // 1. Thêm tiền
        LinearLayout moneyCard = makeCard(ctx);
        TextView moneyLabel = makeSectionTitle(ctx, "Thêm tiền (Tài khoản nhân vật)");
        moneyCard.addView(moneyLabel);

        LinearLayout moneyRow = new LinearLayout(ctx);
        moneyRow.setOrientation(LinearLayout.HORIZONTAL);
        moneyRow.setGravity(Gravity.CENTER_VERTICAL);

        final EditText moneyInput = new EditText(ctx);
        moneyInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        moneyInput.setHint("Nhập số tiền...");
        moneyInput.setText("100000");
        moneyInput.setTextColor(COL_GOLD);
        moneyInput.setHintTextColor(COL_SUBTEXT);
        moneyInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        moneyInput.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setColor(0xFF120F20);
        inputBg.setCornerRadius(dp(8));
        inputBg.setStroke(dp(1), COL_GOLD);
        moneyInput.setBackground(inputBg);
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        inLp.setMargins(0, 0, dp(8), 0);
        moneyRow.addView(moneyInput, inLp);

        Button addCustomBtn = makeActionButton(ctx, "Cộng tiền", 0xFF2E7D32);
        addCustomBtn.setOnClickListener(v -> {
            String raw = moneyInput.getText().toString().trim();
            if (raw.isEmpty()) return;
            try {
                long val = Long.parseLong(raw);
                int clamped = (int) Math.min(99999999L, Math.max(0L, val));
                if (clamped > 0) {
                    nativeAddMoney(clamped);
                    toast("Đã cộng +" + clamped + "$");
                }
            } catch (NumberFormatException ignored) {
                toast("Số tiền không hợp lệ");
            }
        });
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnLp.setMargins(0, 0, dp(8), 0);
        moneyRow.addView(addCustomBtn, btnLp);

        Button plus10kBtn = makeActionButton(ctx, "+10.000$", 0xFFD84315);
        plus10kBtn.setOnClickListener(v -> {
            nativeAddMoney(10000);
            toast("Đã cộng +10.000$");
        });
        moneyRow.addView(plus10kBtn);

        moneyCard.addView(moneyRow);
        contentContainer.addView(moneyCard);

        // 2. Bất tử (God Mode)
        boolean godInit = false;
        boolean infInit = false;
        try {
            godInit = nativeGetGodMode();
            infInit = nativeGetInfiniteAmmo();
        } catch (UnsatisfiedLinkError ignored) {}

        contentContainer.addView(makeSwitchCard(ctx,
                "Bất tử (God Mode)",
                "Đầy máu & giáp liên tục, miễn nhiễm đạn, nổ, cháy, rơi cao, chết đuối & bất tử xe đang lái",
                godInit,
                (btn, checked) -> {
                    nativeSetGodMode(checked);
                    toast(checked ? "Đã BẬT Bất tử" : "Đã TẮT Bất tử");
                }));

        // 3. Vô hạn đạn
        contentContainer.addView(makeSwitchCard(ctx,
                "Vô hạn đạn",
                "Giữ đầy băng đạn và tổng đạn mọi súng, bắn liên tục không cần thay đạn",
                infInit,
                (btn, checked) -> {
                    nativeSetInfiniteAmmo(checked);
                    toast(checked ? "Đã BẬT Vô hạn đạn" : "Đã TẮT Vô hạn đạn");
                }));

        // 4. Nhận tất cả súng
        LinearLayout wepCard = makeCard(ctx);
        wepCard.addView(makeSectionTitle(ctx, "Kho vũ khí đầy đủ"));
        TextView wepDesc = new TextView(ctx);
        wepDesc.setText("Cấp ngay tất cả các nhóm vũ khí (Cận chiến, Súng lục, Shotgun, Tiểu liên, Súng trường, Súng hạng nặng/Tên lửa, Bắn tỉa, Vũ khí ném) với đạn tối đa.");
        wepDesc.setTextColor(COL_SUBTEXT);
        wepDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        wepDesc.setPadding(0, 0, 0, dp(8));
        wepCard.addView(wepDesc);

        Button giveAllBtn = makeActionButton(ctx, "Nhận tất cả súng (Full đạn)", 0xFF6A1B9A);
        giveAllBtn.setOnClickListener(v -> {
            nativeGiveAllWeapons();
            toast("Đã cấp toàn bộ vũ khí!");
        });
        wepCard.addView(giveAllBtn);
        contentContainer.addView(wepCard);
    }

    private void buildVehiclesTab(Context ctx) {
        for (VehicleGroup grp : VEHICLE_GROUPS) {
            LinearLayout card = makeCard(ctx);
            card.addView(makeSectionTitle(ctx, grp.title + " (" + grp.items.length + ")"));

            // 2 cột nút bấm cho dễ cuộn & chạm trên màn hình ngang
            for (int i = 0; i < grp.items.length; i += 2) {
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, dp(3), 0, dp(3));

                for (int col = 0; col < 2; col++) {
                    int idx = i + col;
                    LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    cellLp.setMargins(col == 0 ? 0 : dp(4), 0, col == 0 ? dp(4) : 0, 0);
                    if (idx < grp.items.length) {
                        final VehicleEntry ve = grp.items[idx];
                        Button b = makeListButton(ctx, "[" + ve.id + "] " + ve.name);
                        b.setOnClickListener(v -> {
                            nativeSpawnVehicle(ve.id);
                            toast("Đang thả " + ve.name + " trước mặt bạn!");
                            close();
                        });
                        row.addView(b, cellLp);
                    } else {
                        row.addView(new View(ctx), cellLp);
                    }
                }
                card.addView(row);
            }
            contentContainer.addView(card);
        }
    }

    private void buildMissionsTab(Context ctx) {
        LinearLayout quickCard = makeCard(ctx);
        quickCard.addView(makeSectionTitle(ctx, "Điều khiển nhiệm vụ hiện tại"));
        Button completeBtn = makeActionButton(ctx, "⚡ Hoàn thành nhanh nhiệm vụ hiện tại", 0xFF00838F);
        completeBtn.setOnClickListener(v -> {
            nativeCompleteCurrentMission();
            toast("Đang hoàn thành nhanh nhiệm vụ hiện tại...");
            close();
        });
        quickCard.addView(completeBtn);
        contentContainer.addView(quickCard);

        for (MissionGroup grp : MISSION_GROUPS) {
            LinearLayout card = makeCard(ctx);
            card.addView(makeSectionTitle(ctx, grp.title));
            for (int i = 0; i < grp.items.length; i += 2) {
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, dp(3), 0, dp(3));
                for (int col = 0; col < 2; col++) {
                    int idx = i + col;
                    LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    cellLp.setMargins(col == 0 ? 0 : dp(4), 0, col == 0 ? dp(4) : 0, 0);
                    if (idx < grp.items.length) {
                        final MissionEntry me = grp.items[idx];
                        Button b = makeListButton(ctx, me.name);
                        b.setOnClickListener(v -> {
                            nativeSwitchMission(me.id);
                            toast("Đang chuyển tới: " + me.name);
                            close();
                        });
                        row.addView(b, cellLp);
                    } else {
                        row.addView(new View(ctx), cellLp);
                    }
                }
                card.addView(row);
            }
            contentContainer.addView(card);
        }
    }

    private LinearLayout makeCard(Context ctx) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(COL_CARD_BG);
        bg.setCornerRadius(dp(10));
        bg.setStroke(dp(1), 0xFF39325C);
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(10));
        card.setLayoutParams(lp);
        return card;
    }

    private LinearLayout makeSwitchCard(Context ctx, String titleStr, String descStr, boolean initial,
                                        CompoundButton.OnCheckedChangeListener listener) {
        LinearLayout card = makeCard(ctx);
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView t = makeSectionTitle(ctx, titleStr);
        t.setPadding(0, 0, 0, dp(2));
        TextView d = new TextView(ctx);
        d.setText(descStr);
        d.setTextColor(COL_SUBTEXT);
        d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        textCol.addView(t);
        textCol.addView(d);

        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMargins(0, 0, dp(12), 0);
        row.addView(textCol, tLp);

        Switch sw = new Switch(ctx);
        sw.setChecked(initial);
        sw.setOnCheckedChangeListener(listener);
        row.addView(sw);

        card.addView(row);
        return card;
    }

    private TextView makeSectionTitle(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(COL_GOLD);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setPadding(0, 0, 0, dp(6));
        return tv;
    }

    private Button makeActionButton(Context ctx, String text, int bgColor) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(COL_TEXT);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(8));
        b.setBackground(bg);
        return b;
    }

    private Button makeListButton(Context ctx, String text) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setTextColor(COL_TEXT);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        b.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF2E2852);
        bg.setCornerRadius(dp(6));
        bg.setStroke(dp(1), 0xFF4D4580);
        b.setBackground(bg);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void toast(String msg) {
        Toast.makeText(getContext(), msg, Toast.LENGTH_SHORT).show();
    }
}
