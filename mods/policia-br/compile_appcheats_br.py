#!/usr/bin/env python3
"""
Compiles enhanced appcheats.ysc with the full "Policia BR (LSPDFR)" Mobile Menu
(Duty toggle, 20 Brazilian vehicles, COPOM Callouts, StopThePed & Backup, Uniforms/Peds,
Police Kit & Stations, plus original Cheats) and packs script_wasm.rpf!
"""
import os, sys
sys.path.insert(0, "/home/yran/.gemini/antigravity/brain/5e59d3f9-d812-4598-8403-ec7e6d7c3503/scratch")
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from ysc_builder import YscScript, joaat, pack_script_wasm_rpf
from compile_policia_br import build_pm_bit, build_policia_br

# Static layout in appcheats.ysc
# Arrays of length 40 (slot 0 holds length 40; slots 1..40 hold items 0..39)
ARR_ACT  = 10   # 10..50 (41 slots)
ARR_ARG1 = 51   # 51..91 (41 slots)
ARR_ARG2 = 92   # 92..132 (41 slots)

S_ROW_CNT   = 135
S_CUR_ICON  = 136
S_CUR_SCR   = 137
S_SEL_ROW   = 138
S_NAV_LOCK  = 139
S_RET_HDL   = 140
S_GOD_MODE  = 141
S_NEVER_WNT = 142
S_FAST_RUN  = 143
S_VEH_GOD   = 144
S_PH_MOVED  = 145
S_PH_ORIG_X = 146
S_PH_ORIG_Y = 147
S_PH_ORIG_Z = 148

STATIC_COUNT = 160

# Action IDs stored in ARR_ACT[row]:
ACT_OPEN_SCREEN = 1   # arg1 = screen_id
ACT_SPAWN_VEH   = 2   # arg1 = model_hash
ACT_TELEPORT    = 3   # arg1 = tp_idx
ACT_CHEAT       = 4   # arg1 = cheat_id, arg2 = subarg
ACT_IPC_CMD     = 5   # arg1 = policia_br IPC cmd 1..15 (auto-starts policia_br if needed!)
ACT_TOGGLE_DUTY = 6   # starts or cleanly stops policia_br + changes ped
ACT_SET_PED     = 7   # arg1 = ped model hash
ACT_SET_EUP     = 8   # arg1 = EUP preset id (0..4)

# Screen IDs
SCR_ROOT      = 0
SCR_BEST_VEH  = 1
SCR_PLAYER    = 4
SCR_VEHICLE   = 5
SCR_WORLD     = 6
SCR_TELEPORT  = 7
SCR_PM_HUB    = 10
SCR_PM_VEHS   = 11
SCR_PM_CALLS  = 12
SCR_PM_BACKUP = 13
SCR_PM_FARDAS = 14
SCR_PM_KIT    = 15

# All 20 ported Brazilian police & emergency vehicles!
BR_VEHICLES = [
    ("Trailblazer PMESP",         "police"),
    ("Trailblazer Forca Tatica",  "police2"),
    ("Trailblazer ROTA / BAEP",   "police3"),
    ("Viatura Descaracterizada",  "police4"),
    ("Moto ROCAM (NC 750X)",      "policeb"),
    ("Helicoptero Aguia",         "polmav"),
    ("Renault Duster PMESP",      "policeold1"),
    ("Trailblazer PM 2",          "policeold2"),
    ("S10 Tatica PM",             "policet"),
    ("L200 PRF Rodoviaria",       "sheriff"),
    ("Trailblazer PMPR",          "sheriff2"),
    ("Policia Federal / Civil 1", "fbi"),
    ("Policia Federal / Civil 2", "fbi2"),
    ("Ford Ranger Ambiental",     "pranger"),
    ("Hilux Salva-Vidas",         "lguard"),
    ("Ambulancia SAMU",           "ambulance"),
    ("Bombeiros BMSP",            "firetruk"),
    ("Onibus PM",                 "pbus"),
    ("Duster / Van PM",           "speedo"),
    ("Guincho Policial",          "flatbed"),
]

BEST_VEHICLES = [
    ("Zentorno",  "zentorno"),
    ("Adder",     "adder"),
    ("Turismo R", "turismor"),
    ("Entity XF", "entityxf"),
    ("Infernus",  "infernus"),
    ("Cheetah",   "cheetah"),
    ("Bati 801",  "bati"),
    ("Lazer Jet", "lazer"),
    ("Rhino Tank","rhino"),
]

TELEPORTS = [
    ("DP Central (Mission Row)",  428.0,  -981.0,  30.7),
    ("DP Sandy Shores",          1853.0,  3686.0,  34.3),
    ("DP Paleto Bay",            -446.0,  6014.0,  31.7),
    ("Prisao Bolingbroke",       1846.0,  2585.0,  45.7),
    ("Aeroporto Los Santos",    -1037.0, -2968.0,  14.0),
    ("Topo Maze Bank",            -75.0,  -818.0, 326.2),
    ("Letreiro Vinewood",         711.0,  1198.0, 348.5),
    ("Monte Chiliad",             501.0,  5604.0, 797.9),
    ("Fort Zancudo",            -2047.0,  3132.0,  32.8),
    ("Pier Del Perro",          -1850.0, -1248.0,   8.6),
    ("Casa do Michael",          -813.0,   179.0,  72.2),
    ("Casa do Franklin",            7.0,   547.0, 176.0),
]

# Brazilian EUP Outfit Presets (mapped onto base mp_m_freemode_01 slots we port in Step 4!)
# Tuple: (label, [(comp_id, drawable, texture), ...], [(prop_id, drawable, texture), ...])
# Component IDs: 3=arms/torso, 4=lowr(pants), 6=feet(boots), 7=teef(belt/tie), 8=accs(shirt/gear), 9=task(vest), 10=decl(badge), 11=jbib(jacket/shirt)
# Prop IDs: 0=p_head(hat/cap), 1=p_eyes(glasses)
EUP_PRESETS = [
    # 0: PMESP Radio Patrulha (camisa cinza + colete PMESP c/ brasao + calca cinza + quepe PMESP)
    ("Farda BR: PMESP Patrulha",
     [(3, 0, 0), (4, 4, 0), (6, 24, 0), (7, 8, 0), (8, 10, 0), (9, 8, 0), (10, 1, 0), (11, 2, 1)],
     [(0, 1, 0)]),
    # 1: ROTA Tobias de Aguiar (gandola cinza + colete PMESP + calca preta + boina preta)
    ("Farda BR: ROTA",
     [(3, 1, 0), (4, 4, 1), (6, 24, 0), (7, 8, 0), (8, 10, 1), (9, 8, 0), (10, 1, 1), (11, 10, 4)],
     [(0, 2, 1)]),
    # 2: BAEP / Forca Tatica (gandola preta + colete tatico GOE + calca preta + capacete BAEP)
    ("Farda BR: BAEP / Forca Tatica",
     [(3, 1, 0), (4, 4, 1), (6, 24, 0), (7, 8, 1), (8, 11, 0), (9, 7, 4), (10, 2, 0), (11, 10, 0)],
     [(0, 17, 2)]),
    # 3: PRF Rodoviaria (camisa azul marinho + colete escuro + calca azul + capacete PRF)
    ("Farda BR: PRF Rodoviaria",
     [(3, 0, 0), (4, 7, 0), (6, 24, 0), (7, 8, 0), (8, 10, 0), (9, 4, 4), (10, 1, 0), (11, 2, 3)],
     [(0, 4, 0)]),
    # 4: Policia Civil SP (gandola preta + colete Policia Civil c/ brasao SP + calca preta)
    ("Farda BR: Policia Civil SP",
     [(3, 1, 0), (4, 4, 1), (6, 24, 0), (7, 8, 1), (8, 11, 0), (9, 7, 0), (10, 2, 0), (11, 10, 0)],
     [(0, 2, 1)]),
    # 5: GARRA Tatico (gandola preta + colete GARRA c/ caveira + calca preta)
    ("Farda BR: GARRA Tatico",
     [(3, 1, 0), (4, 4, 1), (6, 24, 0), (7, 8, 1), (8, 11, 0), (9, 7, 1), (10, 2, 0), (11, 10, 0)],
     [(0, 2, 1)]),
]

PED_SKINS = [
    ("Policial PM (Classico)", "s_m_y_cop_01"),
    ("Policial Feminino",      "s_f_y_cop_01"),
    ("Tatico SWAT / BOPE",     "s_m_y_swat_01"),
    ("Rodoviario (Moto)",      "s_m_y_hwaycop_01"),
    ("Sheriff / PRF",          "s_m_y_sheriff_01"),
    ("Agente Federal / Civil", "s_m_m_fibsec_01"),
    ("Paramedico SAMU",        "s_m_m_paramedic_01"),
    ("Bombeiro BMSP",          "s_m_y_fireman_01"),
    ("Voltar: Michael",        "player_zero"),
    ("Voltar: Franklin",       "player_one"),
    ("Voltar: Trevor",         "player_two"),
]


def build_appcheats():
    s = YscScript("appCheats", static_cnt=STATIC_COUNT)
    # Initialize RAGE array lengths at slot 0 of each array
    s.statics_init[ARR_ACT]  = 40
    s.statics_init[ARR_ARG1] = 40
    s.statics_init[ARR_ARG2] = 40

    # =========================================================
    # ENTRYPOINT: __SCRIPT
    # =========================================================
    s.func("__SCRIPT", params=0, num_locals=0)
    s.native("NETWORK_SET_SCRIPT_IS_SAFE_FOR_NETWORK_GAME", 0, 0)
    s.push_int(6); s.store_static(S_CUR_ICON)
    s.push_int(0); s.store_static(S_GOD_MODE)
    s.push_int(0); s.store_static(S_NEVER_WNT)
    s.push_int(0); s.store_static(S_FAST_RUN)
    s.push_int(0); s.store_static(S_VEH_GOD)
    s.push_int(0); s.store_static(S_NAV_LOCK)
    s.push_int(0); s.store_static(S_PH_MOVED)

    # Open root screen (SCR_ROOT = 0, row = 0)
    s.push_int(SCR_ROOT); s.push_int(0); s.call("__SHOW_SCREEN")

    lbl_loop = s.new_label("main_loop")
    s.label(lbl_loop)
    s.push_int(0); s.native("WAIT", 1, 0)

    # Safety check: if phone Scaleform movie unloaded/invalid (e.g. after model/cutscene), close cleanly so it never hangs black!
    l_sf_ok = s.new_label("sf_ok")
    s.load_global(20364); s.native("HAS_SCALEFORM_MOVIE_LOADED", 1, 1); s.inot(); s.jz(l_sf_ok)
    s.call("__CLOSE_PHONE_CLEAN")
    s.call("__CLEANUP_AND_TERMINATE")
    s.label(l_sf_ok)

    # Keep phone clear of car pedals/buttons when player opens Cheats/Policia BR inside a vehicle!
    s.call("__TICK_PHONE_IN_CAR")

    # Check Global_20383.f_1 != 9 (phone not closed)
    lbl_closed = s.new_label("phone_closed")
    lbl_after_state = s.new_label("after_state")
    s.addr_global(20383); s.ioffset_u8_load(1); s.push_int(9); s.ine_jz(lbl_closed)

    # Switch Global_20383.f_1: 7 = root, 8 = subscreen
    l_st7 = s.new_label("st7")
    l_st8 = s.new_label("st8")
    l_st_end = s.new_label("st_end")
    s.addr_global(20383); s.ioffset_u8_load(1)
    s.switch([(7, l_st7), (8, l_st8)])
    s.j(l_st_end)

    s.label(l_st7)
    s.call("__CHECK_FOR_LIST_NAVIGATION")
    s.call("__CHECK_FOR_SELECTION")
    s.j(l_st_end)

    s.label(l_st8)
    s.call("__CHECK_FOR_LIST_NAVIGATION")
    s.call("__CHECK_FOR_SELECTION")
    s.call("__CHECK_FOR_BACK")

    s.label(l_st_end)
    l_no_exit = s.new_label("no_exit")
    s.call("__CHECK_FOR_APPLICATION_EXIT"); s.jz(l_no_exit)
    s.call("__CLEANUP_AND_TERMINATE")
    s.label(l_no_exit)
    s.j(lbl_after_state)

    s.label(lbl_closed)
    s.push_int(6); s.store_global(20385)
    s.call("__CLEANUP_AND_TERMINATE")

    s.label(lbl_after_state)
    l_no_abn = s.new_label("no_abn")
    s.call("__CHECK_FOR_ABNORMAL_EXIT"); s.jz(l_no_abn)
    s.call("__CLEANUP_AND_TERMINATE")
    s.label(l_no_abn)
    s.j(lbl_loop)

    s.ret(0, 0)

    # =========================================================
    # PHONE LIFECYCLE HELPERS (exact match with original appCheats!)
    # =========================================================
    s.func("__CHECK_FOR_ABNORMAL_EXIT", params=0, num_locals=0)
    s.addr_global(20383); s.ioffset_u8_load(1); s.push_int(1); s.ieq()
    s.addr_global(20383); s.ioffset_u8_load(1); s.push_int(3); s.ieq(); s.ior()
    s.addr_global(20383); s.ioffset_u8_load(1); s.push_int(0); s.ieq(); s.ior()
    s.load_global(20327); s.push_int(1); s.ieq(); s.ior()
    l_abn_no = s.new_label("abn_no")
    s.jz(l_abn_no)
    s.push_int(1); s.store_global(20370)
    s.push_int(1); s.ret(0, 1)
    s.label(l_abn_no)
    s.push_int(0); s.ret(0, 1)

    s.func("__CHECK_FOR_APPLICATION_EXIT", params=0, num_locals=0)
    s.load_global(8859); s.push_int(1); s.ieq()
    s.addr_global(20383); s.ioffset_u8_load(1); s.push_int(7); s.ilt(); s.ior()
    l_ex_no = s.new_label("ex_no")
    s.jz(l_ex_no)
    s.push_int(1); s.store_global(20370)
    s.push_int(1); s.ret(0, 1)
    s.label(l_ex_no)
    s.push_int(0); s.ret(0, 1)

    s.func("__CLOSE_PHONE_CLEAN", params=0, num_locals=0)
    s.push_int(3); s.addr_global(20383); s.ioffset_u8_store(1)
    s.push_int(1); s.store_global(20370)
    s.native("DESTROY_MOBILE_PHONE", 0, 0)
    s.push_int(0); s.native("WAIT", 1, 0)
    s.ret(0, 0)

    s.func("__CLEANUP_AND_TERMINATE", params=0, num_locals=0)
    s.push_int(0); s.native("SET_GAME_PAUSED", 1, 0)
    s.native("TERMINATE_THIS_THREAD", 0, 0)
    s.ret(0, 0)

    # __IS_PHONE_CTRL(pad:0, ctrl:1) -> bool
    s.func("__IS_PHONE_CTRL", params=2, num_locals=0)
    s.load_local(0); s.load_local(1); s.native("IS_CONTROL_JUST_PRESSED", 2, 1)
    l_ip_no = s.new_label("ip_no")
    s.jz(l_ip_no)
    s.native("IS_PAUSE_MENU_ACTIVE", 0, 1); s.inot(); s.jz(l_ip_no)
    s.native("IS_WARNING_MESSAGE_ACTIVE", 0, 1); s.inot(); s.jz(l_ip_no)
    s.push_int(1); s.ret(2, 1)
    s.label(l_ip_no)
    s.push_int(0); s.ret(2, 1)

    # __PLAY_SOUND(name: 0)
    s.func("__PLAY_SOUND", params=1, num_locals=0)
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.native("IS_ENTITY_DEAD", 2, 1)
    l_ps_end = s.new_label("ps_end")
    s.inot(); s.jz(l_ps_end)
    s.push_int(-1); s.load_local(0); s.addr_global(20372); s.push_int(1)
    s.native("PLAY_SOUND_FRONTEND", 4, 0)
    s.label(l_ps_end)
    s.ret(1, 0)

    # __NOTIFY(msg: 0)
    s.func("__NOTIFY", params=1, num_locals=0)
    s.push_str("STRING"); s.native("BEGIN_TEXT_COMMAND_THEFEED_POST", 1, 0)
    s.load_local(0); s.native("ADD_TEXT_COMPONENT_SUBSTRING_PLAYER_NAME", 1, 0)
    s.push_int(0); s.push_int(1); s.native("END_TEXT_COMMAND_THEFEED_POST_TICKER", 2, 1)
    s.drop()
    s.ret(1, 0)

    # =========================================================
    # PHONE SCALEFORM HELPERS
    # =========================================================
    s.func("__SET_HEADER", params=1, num_locals=0)
    s.load_global(20364); s.push_str("SET_HEADER"); s.native("BEGIN_SCALEFORM_MOVIE_METHOD", 2, 1); s.drop()
    s.load_local(0); s.native("SCALEFORM_MOVIE_METHOD_ADD_PARAM_PLAYER_NAME_STRING", 1, 0)
    s.native("END_SCALEFORM_MOVIE_METHOD", 0, 0)
    s.ret(1, 0)

    s.func("__CLEAR_LIST", params=0, num_locals=0)
    s.push_int(0); s.store_static(S_ROW_CNT)
    s.load_global(20364); s.push_str("SET_DATA_SLOT_EMPTY"); s.native("BEGIN_SCALEFORM_MOVIE_METHOD", 2, 1); s.drop()
    s.push_int(13); s.native("SCALEFORM_MOVIE_METHOD_ADD_PARAM_INT", 1, 0)
    s.native("END_SCALEFORM_MOVIE_METHOD", 0, 0)
    s.ret(0, 0)

    # __ADD_ROW(text:0, act:1, arg1:2, arg2:3, icon:4)
    s.func("__ADD_ROW", params=5, num_locals=1)
    # local 7 = icon
    s.load_local(4); s.store_local(7)
    l_ic_ok = s.new_label("ic_ok")
    s.load_local(7); s.push_int(0); s.ilt_jz(l_ic_ok)
    s.load_static(S_CUR_ICON); s.store_local(7)
    s.label(l_ic_ok)

    l_ar_full = s.new_label("ar_full")
    s.load_static(S_ROW_CNT); s.push_int(40); s.ilt_jz(l_ar_full)
    # Store act, arg1, arg2 into arrays
    s.load_local(1); s.load_static(S_ROW_CNT); s.addr_static(ARR_ACT);  s.array_store(1)
    s.load_local(2); s.load_static(S_ROW_CNT); s.addr_static(ARR_ARG1); s.array_store(1)
    s.load_local(3); s.load_static(S_ROW_CNT); s.addr_static(ARR_ARG2); s.array_store(1)

    s.load_global(20364); s.push_str("SET_DATA_SLOT"); s.native("BEGIN_SCALEFORM_MOVIE_METHOD", 2, 1); s.drop()
    s.push_int(13); s.native("SCALEFORM_MOVIE_METHOD_ADD_PARAM_INT", 1, 0)
    s.load_static(S_ROW_CNT); s.native("SCALEFORM_MOVIE_METHOD_ADD_PARAM_INT", 1, 0)
    s.load_local(7); s.native("SCALEFORM_MOVIE_METHOD_ADD_PARAM_INT", 1, 0)
    s.load_local(0); s.native("SCALEFORM_MOVIE_METHOD_ADD_PARAM_PLAYER_NAME_STRING", 1, 0)
    s.native("END_SCALEFORM_MOVIE_METHOD", 0, 0)

    s.load_static(S_ROW_CNT); s.push_int(1); s.iadd(); s.store_static(S_ROW_CNT)
    s.label(l_ar_full)
    s.ret(5, 0)

    # __SHOW_LIST(title:0, sel_row:1)
    s.func("__SHOW_LIST", params=2, num_locals=0)
    s.load_global(20364); s.push_str("DISPLAY_VIEW"); s.native("BEGIN_SCALEFORM_MOVIE_METHOD", 2, 1); s.drop()
    s.push_int(13); s.native("SCALEFORM_MOVIE_METHOD_ADD_PARAM_INT", 1, 0)
    s.load_local(1); s.native("SCALEFORM_MOVIE_METHOD_ADD_PARAM_INT", 1, 0)
    s.native("END_SCALEFORM_MOVIE_METHOD", 0, 0)

    s.load_local(0); s.call("__SET_HEADER")

    # Soft keys (Select = CELL_205, Back = CELL_206, Mid = off)
    def emit_softkey(k0, k1, k2, lbl_str=None):
        s.load_global(20364); s.push_str("SET_SOFT_KEYS"); s.native("BEGIN_SCALEFORM_MOVIE_METHOD", 2, 1); s.drop()
        s.push_int(k0); s.native("SCALEFORM_MOVIE_METHOD_ADD_PARAM_INT", 1, 0)
        s.push_int(k1); s.native("SCALEFORM_MOVIE_METHOD_ADD_PARAM_INT", 1, 0)
        s.push_int(k2); s.native("SCALEFORM_MOVIE_METHOD_ADD_PARAM_INT", 1, 0)
        if lbl_str:
            s.push_str(lbl_str); s.native("BEGIN_TEXT_COMMAND_SCALEFORM_STRING", 1, 0)
            s.native("END_TEXT_COMMAND_SCALEFORM_STRING", 0, 0)
        s.native("END_SCALEFORM_MOVIE_METHOD", 0, 0)

    l_no_sk = s.new_label("no_sk")
    l_sk_done = s.new_label("sk_done")
    s.load_global(20371); s.jz(l_no_sk)
    emit_softkey(2, 1, 2, "CELL_205")
    emit_softkey(3, 1, 4, "CELL_206")
    s.j(l_sk_done)
    s.label(l_no_sk)
    emit_softkey(2, 1, 2, None)
    emit_softkey(3, 1, 4, None)
    s.label(l_sk_done)
    emit_softkey(1, 0, 1, None)

    s.addr_global(8253); s.push_int(17); s.native("CLEAR_BIT", 2, 0)
    s.ret(2, 0)

    # __INPUT_EVENT(evt:0)  1=UP, 3=DOWN
    s.func("__INPUT_EVENT", params=1, num_locals=0)
    s.load_global(20364); s.push_str("SET_INPUT_EVENT"); s.native("BEGIN_SCALEFORM_MOVIE_METHOD", 2, 1); s.drop()
    s.load_local(0); s.native("SCALEFORM_MOVIE_METHOD_ADD_PARAM_INT", 1, 0)
    s.native("END_SCALEFORM_MOVIE_METHOD", 0, 0)
    s.push_str("Menu_Navigate"); s.call("__PLAY_SOUND")
    s.ret(1, 0)

    s.func("__CHECK_FOR_LIST_NAVIGATION", params=0, num_locals=0)
    l_nl_ok = s.new_label("nl_ok")
    s.load_static(S_NAV_LOCK); s.jz(l_nl_ok)
    s.native("TIMERA", 0, 1); s.push_int(50); s.igt_jz(l_nl_ok)
    s.push_int(0); s.store_static(S_NAV_LOCK)
    s.label(l_nl_ok)

    # Mouse wheel on PC/keyboard
    l_no_kb = s.new_label("no_kb")
    s.push_int(2); s.native("IS_USING_KEYBOARD_AND_MOUSE", 1, 1); s.jz(l_no_kb)
    l_mw1 = s.new_label("mw1")
    s.push_int(2); s.push_int(181); s.call("__IS_PHONE_CTRL"); s.jz(l_mw1)
    s.push_int(1); s.call("__INPUT_EVENT")
    s.label(l_mw1)
    l_mw2 = s.new_label("mw2")
    s.push_int(2); s.push_int(180); s.call("__IS_PHONE_CTRL"); s.jz(l_mw2)
    s.push_int(3); s.call("__INPUT_EVENT")
    s.label(l_mw2)
    s.label(l_no_kb)

    l_nav_end = s.new_label("nav_end")
    s.load_static(S_NAV_LOCK); s.push_int(0); s.ieq_jz(l_nav_end)
    l_n_up = s.new_label("n_up")
    s.push_int(2); s.load_global(20359); s.call("__IS_PHONE_CTRL"); s.jz(l_n_up)
    s.push_int(1); s.call("__INPUT_EVENT")
    s.push_int(1); s.store_static(S_NAV_LOCK)
    s.push_int(0); s.native("SETTIMERA", 1, 0)
    s.label(l_n_up)
    l_n_dn = s.new_label("n_dn")
    s.push_int(2); s.load_global(20360); s.call("__IS_PHONE_CTRL"); s.jz(l_n_dn)
    s.push_int(3); s.call("__INPUT_EVENT")
    s.push_int(1); s.store_static(S_NAV_LOCK)
    s.push_int(0); s.native("SETTIMERA", 1, 0)
    s.label(l_n_dn)
    s.label(l_nav_end)
    s.ret(0, 0)

    # __ENTER_SCREEN(scr:0)
    s.func("__ENTER_SCREEN", params=1, num_locals=0)
    s.load_local(0); s.push_int(0); s.call("__SHOW_SCREEN")
    l_es_end = s.new_label("es_end")
    s.addr_global(20383); s.ioffset_u8_load(1); s.push_int(3); s.igt_jz(l_es_end)
    l_es_sub = s.new_label("es_sub")
    s.load_local(0); s.push_int(0); s.ieq_jz(l_es_sub)
    s.push_int(7); s.addr_global(20383); s.ioffset_u8_store(1)
    s.j(l_es_end)
    s.label(l_es_sub)
    s.push_int(8); s.addr_global(20383); s.ioffset_u8_store(1)
    s.label(l_es_end)
    s.ret(1, 0)

    # __PARENT_SCREEN(scr:0) -> returns parent screen id
    s.func("__PARENT_SCREEN", params=1, num_locals=0)
    # All PM subscreens 11..15 return to PM Hub (10); everything else returns to Root (0)
    l_to_root = s.new_label("to_root")
    s.load_local(0); s.push_int(11); s.ige_jz(l_to_root)
    s.load_local(0); s.push_int(15); s.ile_jz(l_to_root)
    s.push_int(SCR_PM_HUB); s.ret(1, 1)
    s.label(l_to_root)
    s.push_int(SCR_ROOT); s.ret(1, 1)

    s.func("__CHECK_FOR_BACK", params=0, num_locals=0)
    l_bk_no = s.new_label("bk_no")
    s.push_int(2); s.load_global(20351); s.call("__IS_PHONE_CTRL"); s.jz(l_bk_no)
    s.push_str("Menu_Back"); s.call("__PLAY_SOUND")
    s.push_int(1); s.store_global(20361)
    s.load_static(S_CUR_SCR); s.call("__PARENT_SCREEN"); s.call("__ENTER_SCREEN")
    s.label(l_bk_no)
    s.ret(0, 0)

    # =========================================================
    # IPC & DUTY HELPERS (talks to policia_br.ysc via pm_b0..b3)
    # =========================================================
    # __ENSURE_POLICIA_RUNNING() -> ensures policia_br.ysc is running
    # locals: 2 = deadline
    s.func("__ENSURE_POLICIA_RUNNING", params=0, num_locals=1)
    l_pr_ok = s.new_label("pr_ok")
    s.push_hash("policia_br")
    s.native("GET_NUMBER_OF_THREADS_RUNNING_THE_SCRIPT_WITH_THIS_HASH", 1, 1)
    s.push_int(0); s.igt_jz(l_pr_ok)
    s.ret(0, 0)
    s.label(l_pr_ok)

    s.push_str("policia_br"); s.native("REQUEST_SCRIPT", 1, 0)
    s.native("GET_GAME_TIMER", 0, 1); s.push_int(5000); s.iadd(); s.store_local(2)
    l_pr_w = s.new_label("pr_w")
    l_pr_d = s.new_label("pr_d")
    s.label(l_pr_w)
    s.push_str("policia_br"); s.native("HAS_SCRIPT_LOADED", 1, 1); s.inot(); s.jz(l_pr_d)
    s.native("GET_GAME_TIMER", 0, 1); s.load_local(2); s.ilt_jz(l_pr_d)
    s.push_int(0); s.native("WAIT", 1, 0)
    s.j(l_pr_w)
    s.label(l_pr_d)
    s.push_str("policia_br"); s.native("HAS_SCRIPT_LOADED", 1, 1)
    l_pr_fail = s.new_label("pr_fail")
    s.jz(l_pr_fail)
    s.push_str("policia_br"); s.push_int(4000); s.native("START_NEW_SCRIPT", 2, 1); s.drop()
    s.push_str("policia_br"); s.native("SET_SCRIPT_AS_NO_LONGER_NEEDED", 1, 0)
    s.push_int(0); s.native("WAIT", 1, 0)
    s.ret(0, 0)
    s.label(l_pr_fail)
    s.push_str("~r~Erro:~w~ Script policia_br.ysc nao carregou!"); s.call("__NOTIFY")
    s.ret(0, 0)

    # __SEND_IPC(cmd: local 0)  sends 1..15 to policia_br via pm_b0..b3
    # locals: 3 = deadline
    s.func("__SEND_IPC", params=1, num_locals=1)
    # If cmd != 15 (not shutdown), auto-start policia_br first!
    l_no_autostart = s.new_label("ipc_nas")
    s.load_local(0); s.push_int(15); s.ieq(); s.inot(); s.jz(l_no_autostart)
    s.call("__ENSURE_POLICIA_RUNNING")
    s.label(l_no_autostart)

    # Request needed pm_b0..b4 scripts first (5-bit IPC -> commands 1..31!)
    for b in range(5):
        l_sb = s.new_label(f"req_b{b}")
        s.load_local(0); s.push_int(1 << b); s.iand(); s.jz(l_sb)
        s.push_str(f"pm_b{b}"); s.native("REQUEST_SCRIPT", 1, 0)
        s.label(l_sb)

    # Wait briefly until requested bits are loaded
    s.native("GET_GAME_TIMER", 0, 1); s.push_int(2000); s.iadd(); s.store_local(3)
    for b in range(5):
        l_wb = s.new_label(f"wb{b}")
        l_wd = s.new_label(f"wd{b}")
        s.load_local(0); s.push_int(1 << b); s.iand(); s.jz(l_wd)
        s.label(l_wb)
        s.push_str(f"pm_b{b}"); s.native("HAS_SCRIPT_LOADED", 1, 1); s.inot(); s.jz(l_wd)
        s.native("GET_GAME_TIMER", 0, 1); s.load_local(3); s.ilt_jz(l_wd)
        s.push_int(0); s.native("WAIT", 1, 0)
        s.j(l_wb)
        s.label(l_wd)

    # Spawn all needed bit scripts in the SAME single frame (zero WAIT between them!)
    for b in range(5):
        l_sp = s.new_label(f"sp_b{b}")
        s.load_local(0); s.push_int(1 << b); s.iand(); s.jz(l_sp)
        s.push_str(f"pm_b{b}"); s.push_int(128); s.native("START_NEW_SCRIPT", 2, 1); s.drop()
        s.push_str(f"pm_b{b}"); s.native("SET_SCRIPT_AS_NO_LONGER_NEEDED", 1, 0)
        s.label(l_sp)

    # Yield 2 frames so policia_br processes the command before UI refreshes
    s.push_int(0); s.native("WAIT", 1, 0)
    s.push_int(0); s.native("WAIT", 1, 0)
    s.ret(1, 0)

    # =========================================================
    # __LOAD_MODEL(hash: local 0) -> bool
    # locals: 3 = deadline
    # =========================================================
    s.func("__LOAD_MODEL", params=1, num_locals=1)
    l_lm_f = s.new_label("lm_f")
    s.load_local(0); s.native("IS_MODEL_VALID", 1, 1); s.jz(l_lm_f)
    s.load_local(0); s.native("IS_MODEL_IN_CDIMAGE", 1, 1); s.jz(l_lm_f)
    s.push_str("Carregando..."); s.call("__SET_HEADER")
    s.load_local(0); s.native("REQUEST_MODEL", 1, 0)
    s.native("GET_GAME_TIMER", 0, 1); s.push_int(15000); s.iadd(); s.store_local(3)
    l_lm_w = s.new_label("lm_w")
    l_lm_d = s.new_label("lm_d")
    s.label(l_lm_w)
    s.load_local(0); s.native("HAS_MODEL_LOADED", 1, 1); s.inot(); s.jz(l_lm_d)
    s.native("GET_GAME_TIMER", 0, 1); s.load_local(3); s.ilt_jz(l_lm_d)
    s.push_int(0); s.native("WAIT", 1, 0)
    s.j(l_lm_w)
    s.label(l_lm_d)
    s.load_local(0); s.native("HAS_MODEL_LOADED", 1, 1)
    s.ret(1, 1)
    s.label(l_lm_f)
    s.push_int(0); s.ret(1, 1)

    # =========================================================
    # __EQUIP_KIT() — Police loadout + 100% health & armor
    # locals: 2 = ped
    # =========================================================
    s.func("__EQUIP_KIT", params=0, num_locals=1)
    s.native("PLAYER_PED_ID", 0, 1); s.store_local(2)
    l_ek_end = s.new_label("ek_end")
    s.load_local(2); s.push_int(0); s.native("IS_ENTITY_DEAD", 2, 1); s.inot(); s.jz(l_ek_end)
    for wname, ammo, eq in [
        ("WEAPON_NIGHTSTICK", 1, 0),
        ("WEAPON_FLASHLIGHT", 1, 0),
        ("WEAPON_STUNGUN", 1, 0),
        ("WEAPON_PUMPSHOTGUN", 64, 0),
        ("WEAPON_CARBINERIFLE", 240, 0),
        ("WEAPON_COMBATPISTOL", 120, 1),
    ]:
        s.load_local(2); s.push_hash(wname); s.push_int(ammo); s.push_int(0); s.push_int(eq)
        s.native("GIVE_WEAPON_TO_PED", 5, 0)
    s.load_local(2); s.push_int(100); s.native("SET_PED_ARMOUR", 2, 0)
    s.load_local(2); s.load_local(2); s.native("GET_ENTITY_MAX_HEALTH", 1, 1); s.push_int(0)
    s.native("SET_ENTITY_HEALTH", 3, 0)
    s.label(l_ek_end)
    s.ret(0, 0)

    # =========================================================
    # __SET_PED_MODEL(hash: local 0)
    # =========================================================
    s.func("__SET_PED_MODEL", params=1, num_locals=0)
    l_sp_fail = s.new_label("sp_fail")
    s.load_local(0); s.call("__LOAD_MODEL"); s.jz(l_sp_fail)
    s.native("PLAYER_ID", 0, 1); s.load_local(0); s.native("SET_PLAYER_MODEL", 2, 0)
    s.push_int(0); s.native("WAIT", 1, 0)
    s.native("PLAYER_PED_ID", 0, 1); s.native("SET_PED_DEFAULT_COMPONENT_VARIATION", 1, 0)
    s.load_local(0); s.native("SET_MODEL_AS_NO_LONGER_NEEDED", 1, 0)
    s.call("__EQUIP_KIT")
    s.push_str("~b~PM BR:~w~ Personagem / farda alterada!"); s.call("__NOTIFY")
    s.ret(1, 0)
    s.label(l_sp_fail)
    s.push_str("~r~Erro:~w~ Modelo de personagem indisponivel."); s.call("__NOTIFY")
    s.ret(1, 0)

    # =========================================================
    # __SET_EUP_PRESET(preset_id: local 0)
    # Switches to mp_m_freemode_01 and applies exact Brazilian EUP uniform components!
    # locals: 3 = ped
    # =========================================================
    s.func("__SET_EUP_PRESET", params=1, num_locals=1)
    l_eup_fail = s.new_label("eup_fail")
    s.push_hash("mp_m_freemode_01"); s.call("__LOAD_MODEL"); s.jz(l_eup_fail)
    s.native("PLAYER_ID", 0, 1); s.push_hash("mp_m_freemode_01"); s.native("SET_PLAYER_MODEL", 2, 0)
    s.push_int(0); s.native("WAIT", 1, 0)
    s.push_hash("mp_m_freemode_01"); s.native("SET_MODEL_AS_NO_LONGER_NEEDED", 1, 0)
    s.native("PLAYER_PED_ID", 0, 1); s.store_local(3)
    s.load_local(3); s.native("SET_PED_DEFAULT_COMPONENT_VARIATION", 1, 0)
    # Do NOT call SET_PED_HEAD_BLEND_DATA (libmuguet Vulkan RT head-blend compressor corrupts head/uppr/lowr!).
    # Use clean raw head/hair textures directly (-noheadblend + -disableHeadBlendCompress in config.json).
    s.load_local(3); s.push_int(0); s.push_int(0); s.push_int(0); s.push_int(0)
    s.native("SET_PED_COMPONENT_VARIATION", 5, 0)
    s.load_local(3); s.push_int(2); s.push_int(2); s.push_int(0); s.push_int(0)
    s.native("SET_PED_COMPONENT_VARIATION", 5, 0)
    # Clear old hat/glasses
    s.load_local(3); s.push_int(0); s.native("CLEAR_PED_PROP", 2, 0)
    s.load_local(3); s.push_int(1); s.native("CLEAR_PED_PROP", 2, 0)

    eup_lbls = [s.new_label(f"eup{i}") for i in range(len(EUP_PRESETS))]
    eup_done = s.new_label("eup_done")
    s.load_local(0); s.switch([(i, eup_lbls[i]) for i in range(len(EUP_PRESETS))])
    s.j(eup_lbls[0])

    for i, (label, comps, props) in enumerate(EUP_PRESETS):
        s.label(eup_lbls[i])
        for cid, drw, tex in comps:
            s.load_local(3); s.push_int(cid); s.push_int(drw); s.push_int(tex); s.push_int(0)
            s.native("SET_PED_COMPONENT_VARIATION", 5, 0)
        for pid, drw, tex in props:
            s.load_local(3); s.push_int(pid); s.push_int(drw); s.push_int(tex); s.push_int(1)
            s.native("SET_PED_PROP_INDEX", 5, 0)
        s.push_str(f"~b~Farda equipada:~w~ {label}"); s.call("__NOTIFY")
        s.j(eup_done)

    s.label(eup_done)
    s.call("__EQUIP_KIT")
    s.ret(1, 0)
    s.label(l_eup_fail)
    # Fallback cleanly to classic cop if mp_m_freemode_01 not loaded
    s.push_hash("s_m_y_cop_01"); s.call("__SET_PED_MODEL")
    s.ret(1, 0)

    # =========================================================
    # __SPAWN_VEHICLE(model_hash: local 0)
    # locals: 3..5 = pos, 6 = veh
    # =========================================================
    s.func("__SPAWN_VEHICLE", params=1, num_locals=4)
    l_sv_end = s.new_label("sv_end")
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.native("IS_ENTITY_DEAD", 2, 1)
    s.inot(); s.jz(l_sv_end)
    s.load_local(0); s.call("__LOAD_MODEL"); s.jz(l_sv_end)

    s.native("PLAYER_PED_ID", 0, 1); s.push_float(0.0); s.push_float(6.0); s.push_float(0.5)
    s.native("GET_OFFSET_FROM_ENTITY_IN_WORLD_COORDS", 4, 3); s.store_vec3_local(3)
    s.load_local(0); s.load_vec3_local(3)
    s.native("PLAYER_PED_ID", 0, 1); s.native("GET_ENTITY_HEADING", 1, 1)
    s.push_int(1); s.push_int(1); s.push_int(0)
    s.native("CREATE_VEHICLE", 8, 1); s.store_local(6)

    l_sv_rel = s.new_label("sv_rel")
    s.load_local(6); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(l_sv_rel)
    s.load_local(6); s.push_float(5.0); s.native("SET_VEHICLE_ON_GROUND_PROPERLY", 2, 1); s.drop()
    s.load_local(6); s.push_float(0.0); s.native("SET_VEHICLE_DIRT_LEVEL", 2, 0)
    s.load_local(6); s.push_int(1); s.push_int(1); s.push_int(0); s.native("SET_VEHICLE_ENGINE_ON", 4, 0)
    s.push_str("~g~Viatura spawnada na sua frente!"); s.call("__NOTIFY")
    s.addr_local(6); s.native("SET_VEHICLE_AS_NO_LONGER_NEEDED", 1, 0)
    s.label(l_sv_rel)
    s.load_local(0); s.native("SET_MODEL_AS_NO_LONGER_NEEDED", 1, 0)
    s.label(l_sv_end)
    s.ret(1, 0)

    # =========================================================
    # __TELEPORT_TO(idx: local 0)
    # locals: 3..5 = pos, 6 = deadline, 7 = gz, 8 = ent
    # =========================================================
    s.func("__TELEPORT_TO", params=1, num_locals=6)
    l_tp_end = s.new_label("tp_end")
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.native("IS_ENTITY_DEAD", 2, 1)
    s.inot(); s.jz(l_tp_end)

    tp_lbls = [s.new_label(f"tp{i}") for i in range(len(TELEPORTS))]
    tp_go = s.new_label("tp_go")
    s.load_local(0); s.switch([(i, tp_lbls[i]) for i in range(len(TELEPORTS))])
    s.j(tp_lbls[0])
    for i, (_, tx, ty, tz) in enumerate(TELEPORTS):
        s.label(tp_lbls[i])
        s.push_float(tx); s.store_local(3)
        s.push_float(ty); s.store_local(4)
        s.push_float(tz); s.store_local(5)
        s.j(tp_go)
    s.label(tp_go)

    s.push_str("Carregando..."); s.call("__SET_HEADER")
    s.load_vec3_local(3); s.push_float(120.0); s.push_int(0)
    s.native("NEW_LOAD_SCENE_START_SPHERE", 5, 1); s.drop()
    s.native("GET_GAME_TIMER", 0, 1); s.push_int(10000); s.iadd(); s.store_local(6)
    l_tp_w = s.new_label("tp_w")
    l_tp_d = s.new_label("tp_d")
    s.label(l_tp_w)
    s.native("IS_NEW_LOAD_SCENE_LOADED", 0, 1); s.inot(); s.jz(l_tp_d)
    s.native("GET_GAME_TIMER", 0, 1); s.load_local(6); s.ilt_jz(l_tp_d)
    s.push_int(0); s.native("WAIT", 1, 0)
    s.j(l_tp_w)
    s.label(l_tp_d)
    s.native("NEW_LOAD_SCENE_STOP", 0, 0)

    # Probe ground Z
    s.load_local(3); s.load_local(4); s.load_local(5); s.push_float(50.0); s.fadd()
    s.addr_local(7); s.push_int(0); s.push_int(0)
    s.native("GET_GROUND_Z_FOR_3D_COORD", 6, 1)
    l_no_gz = s.new_label("no_gz")
    s.jz(l_no_gz)
    s.load_local(7); s.push_float(1.0); s.fadd(); s.store_local(5)
    s.label(l_no_gz)

    # Teleport vehicle if driving, else player ped
    s.native("PLAYER_PED_ID", 0, 1); s.store_local(8)
    l_tp_ped = s.new_label("tp_ped")
    s.load_local(8); s.push_int(0); s.native("IS_PED_IN_ANY_VEHICLE", 2, 1); s.jz(l_tp_ped)
    s.load_local(8); s.push_int(0); s.native("GET_VEHICLE_PED_IS_IN", 2, 1); s.store_local(8)
    s.label(l_tp_ped)
    s.load_local(8); s.load_vec3_local(3); s.push_int(0); s.push_int(0); s.push_int(0); s.push_int(1)
    s.native("SET_ENTITY_COORDS", 8, 0)
    s.label(l_tp_end)
    s.ret(1, 0)

    # =========================================================
    # __DO_CHEAT(cid: local 0, sub: local 1)
    # locals: 4 = ped, 5 = veh
    # =========================================================
    s.func("__DO_CHEAT", params=2, num_locals=2)
    s.native("PLAYER_PED_ID", 0, 1); s.store_local(4)
    s.push_int(0); s.store_local(5)
    l_dc_nv = s.new_label("dc_nv")
    s.load_local(4); s.push_int(0); s.native("IS_ENTITY_DEAD", 2, 1); s.inot(); s.jz(l_dc_nv)
    s.load_local(4); s.push_int(0); s.native("IS_PED_IN_ANY_VEHICLE", 2, 1); s.jz(l_dc_nv)
    s.load_local(4); s.push_int(0); s.native("GET_VEHICLE_PED_IS_IN", 2, 1); s.store_local(5)
    s.label(l_dc_nv)

    cids = [1, 2, 3, 4, 5, 6, 10, 11, 12, 13, 14, 15, 16, 20, 21, 22, 23, 30]
    clbls = {c: s.new_label(f"ch{c}") for c in cids}
    l_dc_end = s.new_label("dc_end")
    s.load_local(0); s.switch([(c, clbls[c]) for c in cids])
    s.j(l_dc_end)

    # 1: Heal + Armor
    s.label(clbls[1])
    s.load_local(4); s.load_local(4); s.native("GET_ENTITY_MAX_HEALTH", 1, 1); s.push_int(0); s.native("SET_ENTITY_HEALTH", 3, 0)
    s.load_local(4); s.push_int(100); s.native("SET_PED_ARMOUR", 2, 0)
    s.j(l_dc_end)

    # 2: God mode toggle
    s.label(clbls[2])
    s.load_static(S_GOD_MODE); s.inot(); s.store_static(S_GOD_MODE)
    s.native("PLAYER_ID", 0, 1); s.load_static(S_GOD_MODE); s.native("SET_PLAYER_INVINCIBLE", 2, 0)
    s.j(l_dc_end)

    # 3: Set wanted level (sub)
    s.label(clbls[3])
    s.native("PLAYER_ID", 0, 1); s.load_local(1); s.push_int(0); s.native("SET_PLAYER_WANTED_LEVEL", 3, 0)
    s.native("PLAYER_ID", 0, 1); s.push_int(0); s.native("SET_PLAYER_WANTED_LEVEL_NOW", 2, 0)
    s.j(l_dc_end)

    # 4: Never wanted toggle
    s.label(clbls[4])
    s.load_static(S_NEVER_WNT); s.inot(); s.store_static(S_NEVER_WNT)
    l_nw_off = s.new_label("nw_off")
    s.load_static(S_NEVER_WNT); s.jz(l_nw_off)
    s.push_int(0); s.native("SET_MAX_WANTED_LEVEL", 1, 0)
    s.native("PLAYER_ID", 0, 1); s.native("CLEAR_PLAYER_WANTED_LEVEL", 1, 0)
    s.j(l_dc_end)
    s.label(l_nw_off)
    s.push_int(5); s.native("SET_MAX_WANTED_LEVEL", 1, 0)
    s.j(l_dc_end)

    # 5: Fast run toggle
    s.label(clbls[5])
    s.load_static(S_FAST_RUN); s.inot(); s.store_static(S_FAST_RUN)
    l_fr_off = s.new_label("fr_off")
    s.load_static(S_FAST_RUN); s.jz(l_fr_off)
    s.native("PLAYER_ID", 0, 1); s.push_float(1.49); s.native("SET_RUN_SPRINT_MULTIPLIER_FOR_PLAYER", 2, 0)
    s.native("PLAYER_ID", 0, 1); s.push_float(1.49); s.native("SET_SWIM_MULTIPLIER_FOR_PLAYER", 2, 0)
    s.j(l_dc_end)
    s.label(l_fr_off)
    s.native("PLAYER_ID", 0, 1); s.push_float(1.0); s.native("SET_RUN_SPRINT_MULTIPLIER_FOR_PLAYER", 2, 0)
    s.native("PLAYER_ID", 0, 1); s.push_float(1.0); s.native("SET_SWIM_MULTIPLIER_FOR_PLAYER", 2, 0)
    s.j(l_dc_end)

    # 6: Equip full Police Kit
    s.label(clbls[6])
    s.call("__EQUIP_KIT")
    s.push_str("~b~PM BR:~w~ Armamento policial e colete equipados!"); s.call("__NOTIFY")
    s.j(l_dc_end)

    # 10: Repair + Clean vehicle
    s.label(clbls[10])
    s.load_local(5); s.jz(l_dc_end)
    s.load_local(5); s.native("SET_VEHICLE_FIXED", 1, 0)
    s.load_local(5); s.push_float(0.0); s.native("SET_VEHICLE_DIRT_LEVEL", 2, 0)
    s.j(l_dc_end)

    # 11: Clean vehicle
    s.label(clbls[11])
    s.load_local(5); s.jz(l_dc_end)
    s.load_local(5); s.push_float(0.0); s.native("SET_VEHICLE_DIRT_LEVEL", 2, 0)
    s.j(l_dc_end)

    # 12: Flip upright
    s.label(clbls[12])
    s.load_local(5); s.jz(l_dc_end)
    s.load_local(5); s.push_float(5.0); s.native("SET_VEHICLE_ON_GROUND_PROPERLY", 2, 1); s.drop()
    s.j(l_dc_end)

    # 13: Boost forward
    s.label(clbls[13])
    s.load_local(5); s.jz(l_dc_end)
    s.load_local(5); s.push_float(45.0); s.native("SET_VEHICLE_FORWARD_SPEED", 2, 0)
    s.j(l_dc_end)

    # 14: Stop vehicle
    s.label(clbls[14])
    s.load_local(5); s.jz(l_dc_end)
    s.load_local(5); s.push_float(0.0); s.native("SET_VEHICLE_FORWARD_SPEED", 2, 0)
    s.j(l_dc_end)

    # 15: Vehicle god mode toggle
    s.label(clbls[15])
    s.load_static(S_VEH_GOD); s.inot(); s.store_static(S_VEH_GOD)
    s.load_local(5); s.jz(l_dc_end)
    s.load_local(5); s.load_static(S_VEH_GOD); s.native("SET_ENTITY_INVINCIBLE", 2, 0)
    s.j(l_dc_end)

    # 16: Toggle Siren!
    s.label(clbls[16])
    s.load_local(5); s.jz(l_dc_end)
    s.load_local(5); s.load_local(5); s.native("IS_VEHICLE_SIREN_ON", 1, 1); s.inot()
    s.native("SET_VEHICLE_SIREN", 2, 0)
    s.j(l_dc_end)

    # 20: Time of day (sub = hour)
    s.label(clbls[20])
    s.load_local(1); s.push_int(0); s.push_int(0); s.native("SET_CLOCK_TIME", 3, 0)
    s.j(l_dc_end)

    # 21: Weather (sub: 0=sunny, 1=clouds, 2=rain, 3=thunder, 4=fog, 5=snow)
    s.label(clbls[21])
    w_names = ["EXTRASUNNY", "CLOUDS", "RAIN", "THUNDER", "FOGGY", "SNOW"]
    w_lbls = [s.new_label(f"w{i}") for i in range(len(w_names))]
    s.load_local(1); s.switch([(i, w_lbls[i]) for i in range(len(w_names))])
    s.j(l_dc_end)
    for i, wn in enumerate(w_names):
        s.label(w_lbls[i])
        s.push_str(wn); s.native("SET_WEATHER_TYPE_NOW_PERSIST", 1, 0)
        s.j(l_dc_end)

    # 22: Clear weather persist
    s.label(clbls[22])
    s.native("CLEAR_WEATHER_TYPE_PERSIST", 0, 0)
    s.j(l_dc_end)

    # 23: Game speed (sub: 25, 100, 200 -> /100.0)
    s.label(clbls[23])
    s.load_local(1); s.i2f(); s.push_float(100.0); s.fdiv()
    s.native("SET_TIME_SCALE", 1, 0)
    s.j(l_dc_end)

    # 30: unused placeholder
    s.label(clbls[30])
    s.label(l_dc_end)
    s.ret(2, 0)

    # =========================================================
    # __CHECK_FOR_SELECTION()
    # locals: 2=row, 3=act, 4=arg1, 5=arg2, 6=deadline
    # =========================================================
    s.func("__CHECK_FOR_SELECTION", params=0, num_locals=5)
    l_sel_end = s.new_label("sel_end")
    s.load_global(20361); s.push_int(0); s.ieq_jz(l_sel_end)
    s.push_int(2); s.load_global(20352); s.call("__IS_PHONE_CTRL"); s.jz(l_sel_end)
    s.push_str("Menu_Accept"); s.call("__PLAY_SOUND")
    s.push_int(1); s.store_global(20361)

    s.load_global(20364); s.push_str("GET_CURRENT_SELECTION"); s.native("BEGIN_SCALEFORM_MOVIE_METHOD", 2, 1); s.drop()
    s.native("END_SCALEFORM_MOVIE_METHOD_RETURN_VALUE", 0, 1); s.store_static(S_RET_HDL)
    s.native("GET_GAME_TIMER", 0, 1); s.push_int(500); s.iadd(); s.store_local(6)
    l_rw = s.new_label("rw")
    l_rd = s.new_label("rd")
    s.label(l_rw)
    s.load_static(S_RET_HDL); s.native("IS_SCALEFORM_MOVIE_METHOD_RETURN_VALUE_READY", 1, 1); s.inot(); s.jz(l_rd)
    # Prevent infinite deadlock if phone scaleform resets mid-selection!
    l_rw_ok = s.new_label("rw_ok")
    s.native("GET_GAME_TIMER", 0, 1); s.load_local(6); s.igt_jz(l_rw_ok)
    s.call("__CLOSE_PHONE_CLEAN")
    s.call("__CLEANUP_AND_TERMINATE")
    s.label(l_rw_ok)
    s.push_int(0); s.native("WAIT", 1, 0)
    s.j(l_rw)
    s.label(l_rd)
    s.load_static(S_RET_HDL); s.native("GET_SCALEFORM_MOVIE_METHOD_RETURN_VALUE_INT", 1, 1); s.store_local(2)

    s.load_local(2); s.push_int(0); s.ige_jz(l_sel_end)
    s.load_local(2); s.load_static(S_ROW_CNT); s.ilt_jz(l_sel_end)

    s.load_local(2); s.store_static(S_SEL_ROW)
    s.load_local(2); s.addr_static(ARR_ACT);  s.array_load(1); s.store_local(3)
    s.load_local(2); s.addr_static(ARR_ARG1); s.array_load(1); s.store_local(4)
    s.load_local(2); s.addr_static(ARR_ARG2); s.array_load(1); s.store_local(5)

    # Dispatch by action ID 1..8
    a_lbls = {a: s.new_label(f"act{a}") for a in range(1, 9)}
    s.load_local(3); s.switch([(a, a_lbls[a]) for a in range(1, 9)])
    s.j(l_sel_end)

    # 1: Open screen
    s.label(a_lbls[1])
    s.load_local(4); s.call("__ENTER_SCREEN")
    s.j(l_sel_end)

    # 2: Spawn vehicle
    s.label(a_lbls[2])
    s.load_local(4); s.call("__SPAWN_VEHICLE")
    s.load_static(S_CUR_SCR); s.load_static(S_SEL_ROW); s.call("__SHOW_SCREEN")
    s.j(l_sel_end)

    # 3: Teleport (if idx == 0 DP Central, also ensure policia_br station menu is active & close phone!)
    s.label(a_lbls[3])
    l_tp_norm = s.new_label("tp_norm")
    s.load_local(4); s.push_int(0); s.ieq_jz(l_tp_norm)
    s.call("__CLOSE_PHONE_CLEAN")
    s.load_local(4); s.call("__TELEPORT_TO")
    s.call("__ENSURE_POLICIA_RUNNING")
    s.push_str("~b~DELEGACIA PMESP:~w~ Pressione E no marcador azul para abrir o Menu LSPDFR!"); s.call("__NOTIFY")
    s.call("__CLEANUP_AND_TERMINATE")
    s.j(l_sel_end)
    s.label(l_tp_norm)
    s.load_local(4); s.call("__TELEPORT_TO")
    s.load_static(S_CUR_SCR); s.load_static(S_SEL_ROW); s.call("__SHOW_SCREEN")
    s.j(l_sel_end)

    # 4: Cheat
    s.label(a_lbls[4])
    s.load_local(4); s.load_local(5); s.call("__DO_CHEAT")
    s.load_static(S_CUR_SCR); s.load_static(S_SEL_ROW); s.call("__SHOW_SCREEN")
    s.j(l_sel_end)

    # 5: Send IPC command to policia_br
    s.label(a_lbls[5])
    s.load_local(4); s.call("__SEND_IPC")
    s.load_static(S_CUR_SCR); s.load_static(S_SEL_ROW); s.call("__SHOW_SCREEN")
    s.j(l_sel_end)

    # 6: Toggle On-Duty / Off-Duty! (Close phone cleanly BEFORE SET_PLAYER_MODEL to avoid black-screen lock!)
    s.label(a_lbls[6])
    s.call("__CLOSE_PHONE_CLEAN")
    l_go_on = s.new_label("go_on")
    l_td_done = s.new_label("td_done")
    s.push_hash("policia_br")
    s.native("GET_NUMBER_OF_THREADS_RUNNING_THE_SCRIPT_WITH_THIS_HASH", 1, 1)
    s.push_int(0); s.igt_jz(l_go_on)
    # Currently ON DUTY -> send clean shutdown IPC 15 + restore Michael if on cop ped
    s.push_int(15); s.call("__SEND_IPC")
    s.push_hash("player_zero"); s.call("__SET_PED_MODEL")
    s.j(l_td_done)
    s.label(l_go_on)
    # Currently OFF DUTY -> switch to cop & start policia_br!
    s.push_hash("s_m_y_cop_01"); s.call("__SET_PED_MODEL")
    s.call("__ENSURE_POLICIA_RUNNING")
    s.label(l_td_done)
    s.call("__CLEANUP_AND_TERMINATE")
    s.j(l_sel_end)

    # 7: Set ped model (close phone cleanly BEFORE SET_PLAYER_MODEL!)
    s.label(a_lbls[7])
    s.call("__CLOSE_PHONE_CLEAN")
    s.load_local(4); s.call("__SET_PED_MODEL")
    s.call("__CLEANUP_AND_TERMINATE")
    s.j(l_sel_end)

    # 8: Set Brazilian EUP preset! (close phone cleanly BEFORE SET_PLAYER_MODEL!)
    s.label(a_lbls[8])
    s.call("__CLOSE_PHONE_CLEAN")
    s.load_local(4); s.call("__SET_EUP_PRESET")
    s.call("__CLEANUP_AND_TERMINATE")

    s.label(l_sel_end)
    s.ret(0, 0)

    # =========================================================
    # __SHOW_SCREEN(scr: local 0, sel_row: local 1)
    # =========================================================
    s.func("__SHOW_SCREEN", params=2, num_locals=0)
    s.load_local(0); s.store_static(S_CUR_SCR)
    s.call("__CLEAR_LIST")

    def add_row(txt, act, a1=0, a2=0, icon=6):
        s.push_str(txt); s.push_int(act); s.push_int(a1); s.push_int(a2); s.push_int(icon)
        s.call("__ADD_ROW")

    def add_veh_row(txt, model_name, icon=3):
        s.push_str(txt); s.push_int(ACT_SPAWN_VEH); s.push_hash(model_name); s.push_int(0); s.push_int(icon)
        s.call("__ADD_ROW")

    def add_ped_row(txt, ped_name, icon=8):
        s.push_str(txt); s.push_int(ACT_SET_PED); s.push_hash(ped_name); s.push_int(0); s.push_int(icon)
        s.call("__ADD_ROW")

    def show_title(title):
        s.push_str(title); s.load_local(1); s.call("__SHOW_LIST")

    scr_ids = [SCR_ROOT, SCR_BEST_VEH, SCR_PLAYER, SCR_VEHICLE, SCR_WORLD, SCR_TELEPORT,
               SCR_PM_HUB, SCR_PM_VEHS, SCR_PM_CALLS, SCR_PM_BACKUP, SCR_PM_FARDAS, SCR_PM_KIT]
    slbls = {sid: s.new_label(f"scr{sid}") for sid in scr_ids}
    l_ss_end = s.new_label("ss_end")
    s.load_local(0); s.switch([(sid, slbls[sid]) for sid in scr_ids])
    s.j(l_ss_end)

    # --- SCR_ROOT (0) ---
    s.label(slbls[SCR_ROOT])
    add_row("Policia BR (LSPDFR)",    ACT_OPEN_SCREEN, SCR_PM_HUB,    0, 8)
    add_row("Viaturas BR (20)",       ACT_OPEN_SCREEN, SCR_PM_VEHS,   0, 3)
    add_row("Ocorrencias COPOM",      ACT_OPEN_SCREEN, SCR_PM_CALLS,  0, 12)
    add_row("Abordagem e Apoio PM",   ACT_OPEN_SCREEN, SCR_PM_BACKUP, 0, 6)
    add_row("Fardas / Personagem PM", ACT_OPEN_SCREEN, SCR_PM_FARDAS, 0, 8)
    add_row("Kit Policial e DPs",     ACT_OPEN_SCREEN, SCR_PM_KIT,    0, 9)
    add_row("Cheats: Jogador",        ACT_OPEN_SCREEN, SCR_PLAYER,    0, 8)
    add_row("Cheats: Veiculo Atual",  ACT_OPEN_SCREEN, SCR_VEHICLE,   0, 9)
    add_row("Cheats: Mundo / Clima",  ACT_OPEN_SCREEN, SCR_WORLD,     0, 11)
    add_row("Cheats: Teleporte",      ACT_OPEN_SCREEN, SCR_TELEPORT,  0, 12)
    add_row("Cheats: Super Carros",   ACT_OPEN_SCREEN, SCR_BEST_VEH,  0, 3)
    show_title("Policia BR / Cheats")
    s.j(l_ss_end)

    # --- SCR_PM_HUB (10) ---
    s.label(slbls[SCR_PM_HUB])
    # Live duty status row!
    l_duty_off = s.new_label("duty_off")
    l_duty_nxt = s.new_label("duty_nxt")
    s.push_hash("policia_br")
    s.native("GET_NUMBER_OF_THREADS_RUNNING_THE_SCRIPT_WITH_THIS_HASH", 1, 1)
    s.push_int(0); s.igt_jz(l_duty_off)
    add_row("Sair de Servico [EM PATRULHA]", ACT_TOGGLE_DUTY, 0, 0, 8)
    s.j(l_duty_nxt)
    s.label(l_duty_off)
    add_row("Entrar de Servico (Modo PM)",   ACT_TOGGLE_DUTY, 0, 0, 8)
    s.label(l_duty_nxt)

    add_row("Ir para Delegacia (Menu LSPDFR)", ACT_TELEPORT, 0, 0, 12)
    add_row("Ocorrencias COPOM",       ACT_OPEN_SCREEN, SCR_PM_CALLS,  0, 12)
    add_row("Abordagem e Apoio PM",    ACT_OPEN_SCREEN, SCR_PM_BACKUP, 0, 6)
    add_row("Viaturas BR (20)",        ACT_OPEN_SCREEN, SCR_PM_VEHS,   0, 3)
    add_row("Fardas / Personagem PM",  ACT_OPEN_SCREEN, SCR_PM_FARDAS, 0, 8)
    add_row("Kit Policial e DPs",      ACT_OPEN_SCREEN, SCR_PM_KIT,    0, 9)
    show_title("Policia BR (LSPDFR)")
    s.j(l_ss_end)

    # --- SCR_PM_VEHS (11) ---
    s.label(slbls[SCR_PM_VEHS])
    for label, model in BR_VEHICLES:
        add_veh_row(label, model, 3)
    show_title("Viaturas BR (20)")
    s.j(l_ss_end)

    # --- SCR_PM_CALLS (12) ---
    s.label(slbls[SCR_PM_CALLS])
    add_row("Perseguicao: Carro Roubado",    ACT_IPC_CMD, 2, 0, 12)
    add_row("Fuga em Moto (ROCAM)",          ACT_IPC_CMD, 3, 0, 12)
    add_row("Assalto / Suspeito Armado",     ACT_IPC_CMD, 4, 0, 12)
    add_row("Tiroteio / Gangue (3 Suspeitos)",ACT_IPC_CMD, 5, 0, 12)
    add_row("Motorista Perigoso / Alta Vel.",ACT_IPC_CMD, 6, 0, 12)
    add_row("Alternar Patrulha Automatica",  ACT_IPC_CMD, 1, 0, 6)
    add_row("Cancelar Ocorrencia Atual",     ACT_IPC_CMD, 7, 0, 6)
    show_title("Ocorrencias COPOM")
    s.j(l_ss_end)

    # --- SCR_PM_BACKUP (13) ---
    s.label(slbls[SCR_PM_BACKUP])
    add_row("Dar Voz de Prisao (Render)",      ACT_IPC_CMD,  8, 0, 8)
    add_row("Revistar Suspeito (Busca)",       ACT_IPC_CMD, 17, 0, 8)
    add_row("Prender / Algemar Suspeito",      ACT_IPC_CMD,  9, 0, 8)
    add_row("Parceiro PM (Entra no Carro)",    ACT_IPC_CMD, 16, 0, 3)
    add_row("Reforco PM (Viatura + 2 PMs)",    ACT_IPC_CMD, 10, 0, 3)
    add_row("Apoio Tatico (ROTA/BAEP + 4)",    ACT_IPC_CMD, 11, 0, 3)
    add_row("Apoio Aereo (Helicoptero Aguia)", ACT_IPC_CMD, 12, 0, 3)
    add_row("Chamar SAMU (Curar + Municao)",   ACT_IPC_CMD, 13, 0, 8)
    add_row("Dispensar Todos Reforcos",        ACT_IPC_CMD, 14, 0, 6)
    show_title("Abordagem e Apoio")
    s.j(l_ss_end)

    # --- SCR_PM_FARDAS (14) ---
    s.label(slbls[SCR_PM_FARDAS])
    for i, (label, _, _) in enumerate(EUP_PRESETS):
        add_row(label, ACT_SET_EUP, i, 0, 8)
    for label, ped in PED_SKINS:
        add_ped_row(label, ped, 8)
    show_title("Fardas / Personagem")
    s.j(l_ss_end)

    # --- SCR_PM_KIT (15) ---
    s.label(slbls[SCR_PM_KIT])
    add_row("Equipar Armamento PM + Colete", ACT_CHEAT,  6, 0, 8)
    add_row("Ligar / Desligar Sirene",       ACT_CHEAT, 16, 0, 9)
    add_row("Consertar e Limpar Viatura",    ACT_CHEAT, 10, 0, 9)
    add_row("Viatura Blindada (God Mode)",   ACT_CHEAT, 15, 0, 9)
    add_row("Ir para DP Central",            ACT_TELEPORT, 0, 0, 12)
    add_row("Ir para DP Sandy Shores",       ACT_TELEPORT, 1, 0, 12)
    add_row("Ir para DP Paleto Bay",         ACT_TELEPORT, 2, 0, 12)
    add_row("Ir para Prisao Bolingbroke",    ACT_TELEPORT, 3, 0, 12)
    show_title("Kit Policial e DPs")
    s.j(l_ss_end)

    # --- SCR_BEST_VEH (1) ---
    s.label(slbls[SCR_BEST_VEH])
    for label, model in BEST_VEHICLES:
        add_veh_row(label, model, 3)
    show_title("Super Carros")
    s.j(l_ss_end)

    # --- SCR_PLAYER (4) ---
    s.label(slbls[SCR_PLAYER])
    add_row("Curar Vida e Colete",     ACT_CHEAT, 1, 0, 8)
    add_row("Alternar Imortalidade",   ACT_CHEAT, 2, 0, 8)
    add_row("Limpar Estrelas (0)",     ACT_CHEAT, 3, 0, 8)
    add_row("Nivel Procurado: 3",      ACT_CHEAT, 3, 3, 8)
    add_row("Nivel Procurado: 5",      ACT_CHEAT, 3, 5, 8)
    add_row("Alternar Nunca Procurado",ACT_CHEAT, 4, 0, 8)
    add_row("Alternar Corrida Rapida", ACT_CHEAT, 5, 0, 8)
    add_row("Equipar Armas PM",        ACT_CHEAT, 6, 0, 8)
    show_title("Jogador")
    s.j(l_ss_end)

    # --- SCR_VEHICLE (5) ---
    s.label(slbls[SCR_VEHICLE])
    add_row("Consertar e Limpar",     ACT_CHEAT, 10, 0, 9)
    add_row("Ligar / Desligar Sirene",ACT_CHEAT, 16, 0, 9)
    add_row("Desvirar Veiculo",       ACT_CHEAT, 12, 0, 9)
    add_row("Turbo para Frente",      ACT_CHEAT, 13, 0, 9)
    add_row("Frear Total (Parar)",    ACT_CHEAT, 14, 0, 9)
    add_row("Alternar Veiculo Imortal",ACT_CHEAT,15, 0, 9)
    show_title("Veiculo Atual")
    s.j(l_ss_end)

    # --- SCR_WORLD (6) ---
    s.label(slbls[SCR_WORLD])
    add_row("Hora: Dia (12:00)",   ACT_CHEAT, 20, 12, 11)
    add_row("Hora: Tarde (17:00)", ACT_CHEAT, 20, 17, 11)
    add_row("Hora: Noite (22:00)", ACT_CHEAT, 20, 22, 11)
    add_row("Hora: Madrugada (00:00)", ACT_CHEAT, 20, 0, 11)
    add_row("Clima: Ensolarado",   ACT_CHEAT, 21, 0, 11)
    add_row("Clima: Nublado",      ACT_CHEAT, 21, 1, 11)
    add_row("Clima: Chuva",        ACT_CHEAT, 21, 2, 11)
    add_row("Clima: Tempestade",   ACT_CHEAT, 21, 3, 11)
    add_row("Clima: Neblina",      ACT_CHEAT, 21, 4, 11)
    add_row("Clima: Automatico",   ACT_CHEAT, 22, 0, 11)
    add_row("Velocidade: Normal",  ACT_CHEAT, 23, 100, 11)
    add_row("Velocidade: Camera Lenta", ACT_CHEAT, 23, 25, 11)
    show_title("Mundo / Clima")
    s.j(l_ss_end)

    # --- SCR_TELEPORT (7) ---
    s.label(slbls[SCR_TELEPORT])
    for i, (label, _, _, _) in enumerate(TELEPORTS):
        add_row(label, ACT_TELEPORT, i, 0, 12)
    show_title("Teleporte")

    s.label(l_ss_end)
    s.ret(2, 0)

    # =========================================================
    # __TICK_PHONE_IN_CAR() -> moves 3D phone away from right-side car buttons when in a vehicle!
    # locals: 2=x, 3=y, 4=z
    # =========================================================
    s.func("__TICK_PHONE_IN_CAR", params=0, num_locals=3)
    l_ac_ph_end = s.new_label("ac_ph_end")
    l_ac_ph_onfoot = s.new_label("ac_ph_onfoot")
    l_ac_ph_already = s.new_label("ac_ph_already")

    s.addr_local(2); s.native("GET_MOBILE_PHONE_POSITION", 1, 0)
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(0)
    s.native("IS_PED_IN_ANY_VEHICLE", 2, 1); s.jz(l_ac_ph_onfoot)

    s.load_local(3); s.push_float(-45.0); s.fgt(); s.jz(l_ac_ph_end)
    s.load_local(2); s.push_float(5.0); s.fgt(); s.jz(l_ac_ph_end)

    s.load_static(S_PH_MOVED); s.push_int(0); s.ieq_jz(l_ac_ph_already)
    s.load_local(2); s.store_static(S_PH_ORIG_X)
    s.load_local(3); s.store_static(S_PH_ORIG_Y)
    s.load_local(4); s.store_static(S_PH_ORIG_Z)
    s.push_int(1); s.store_static(S_PH_MOVED)
    s.label(l_ac_ph_already)

    s.load_local(2); s.push_float(-0.45); s.fmul()
    s.load_local(3); s.push_float(22.0); s.fadd()
    s.load_local(4)
    s.native("SET_MOBILE_PHONE_POSITION", 3, 0)
    s.j(l_ac_ph_end)

    s.label(l_ac_ph_onfoot)
    s.load_static(S_PH_MOVED); s.jz(l_ac_ph_end)
    s.push_int(0); s.store_static(S_PH_MOVED)
    s.load_local(3); s.push_float(-45.0); s.fgt(); s.jz(l_ac_ph_end)
    s.load_static(S_PH_ORIG_X)
    s.load_static(S_PH_ORIG_Y)
    s.load_static(S_PH_ORIG_Z)
    s.native("SET_MOBILE_PHONE_POSITION", 3, 0)

    s.label(l_ac_ph_end)
    s.ret(0, 0)

    return s.build_rsc7(verify=True)


def patch_cellphone_flashhand(orig_rpf_path: str):
    """Patch cellphone_flashhand.ysc so 'Cheats' (appCheats / Policia BR) ALWAYS appears
    in slot 8 (9th slot on phone) in Story Mode too — removing the WasmSandbox-only gate."""
    import struct, zlib
    import rpf7_android as rpf
    import disasm_ysc

    with open(orig_rpf_path, "rb") as f:
        orig = f.read()
    magic, cnt, nlen, enc_flag = struct.unpack_from("<4I", orig, 0)
    assert magic == 0x52504637 and enc_flag == 0x0FFFFFF9
    ent_raw = rpf.aes1_dec(orig[16:16 + cnt * 16])
    nam_raw = rpf.aes1_dec(orig[16 + cnt * 16:16 + cnt * 16 + nlen])

    for i in range(1, cnt):
        b = ent_raw[i * 16:(i + 1) * 16]
        no = struct.unpack_from("<H", b, 0)[0]
        nm = nam_raw[no:nam_raw.index(b"\x00", no)].decode("ascii")
        if nm == "cellphone_flashhand.ysc":
            csz = b[2] | (b[3] << 8) | (b[4] << 16)
            off = ((b[5] | (b[6] << 8) | (b[7] << 16)) & 0x7FFFFF) * 512
            sys_flags, gfx_flags = struct.unpack_from("<2I", b, 8)
            blob = orig[off:off + csz]
            hdr = blob[:16]
            raw = bytearray(zlib.decompress(rpf.aes1_dec(blob[16:]), -15))

            # Exact sequence at code+0x91E5:
            # PUSH_CONST_S16 0x7D89 ("WasmSandbox"); STRING; NATIVE(1,1,98); JZ +0x003B
            needle = bytes.fromhex("43897d662c050062563b00")
            patched = bytes.fromhex("43897d662c0500622b0000")  # DROP; NOP; NOP
            cnt_hits = raw.count(needle)
            assert cnt_hits == 1, f"Expected 1 WasmSandbox gate in cellphone_flashhand.ysc, got {cnt_hits}"
            pos = raw.index(needle)
            raw[pos:pos + len(needle)] = patched

            # Verify disassembly integrity
            y = disasm_ysc.parse_ysc(bytes(raw))
            txt = disasm_ysc.disasm(y)
            assert "091ED: DROP" in txt and "091EE: NOP" in txt, "Patch verification failed!"

            comp = rpf.raw_deflate(bytes(raw))
            enc = rpf.aes1_enc(comp)
            return hdr + enc, sys_flags, gfx_flags
    raise RuntimeError("cellphone_flashhand.ysc not found in orig RPF")


def main():
    scratch = "/home/yran/.gemini/antigravity/brain/5e59d3f9-d812-4598-8403-ec7e6d7c3503/scratch"
    orig_rpf = os.path.join(scratch, "script_wasm.rpf.orig")

    print("Compiling appcheats.ysc ...")
    ac_blob, ac_sf, ac_gf = build_appcheats()
    print(f"  appcheats.ysc OK: {len(ac_blob)} B, sys_flags={hex(ac_sf)}")

    print("Patching cellphone_flashhand.ysc (unlock Cheats icon in Story Mode) ...")
    cf_blob, cf_sf, cf_gf = patch_cellphone_flashhand(orig_rpf)
    print(f"  cellphone_flashhand.ysc OK: {len(cf_blob)} B, sys_flags={hex(cf_sf)}")

    print("Compiling policia_br.ysc ...")
    pb_blob, pb_sf, pb_gf = build_policia_br()
    print(f"  policia_br.ysc OK: {len(pb_blob)} B, sys_flags={hex(pb_sf)}")

    add_map = {"policia_br.ysc": (pb_blob, pb_sf, pb_gf)}
    for b in range(5):
        bit_blob, bit_sf, bit_gf = build_pm_bit(b)
        add_map[f"pm_b{b}.ysc"] = (bit_blob, bit_sf, bit_gf)
        print(f"  pm_b{b}.ysc OK: {len(bit_blob)} B")

    out_rpf = os.path.join(scratch, "script_wasm_policia.rpf")
    sz = pack_script_wasm_rpf(
        orig_rpf,
        replace_map={
            "appcheats.ysc": (ac_blob, ac_sf, ac_gf),
            "cellphone_flashhand.ysc": (cf_blob, cf_sf, cf_gf),
        },
        add_map=add_map,
        out_path=out_rpf,
    )
    print(f"Packed {out_rpf}: {sz} bytes ({sz/1024:.1f} KB)")

if __name__ == "__main__":
    main()
