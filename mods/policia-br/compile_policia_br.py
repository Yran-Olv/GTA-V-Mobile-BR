#!/usr/bin/env python3
"""
Compiles pm_sig.ysc (IPC signal helper) and policia_br.ysc (persistent Brazilian Police
Patrol / Mini-LSPDFR background engine) for GTA V Android (Grand-V Mobile).
"""
import sys
sys.path.insert(0, "/home/yran/.gemini/antigravity/brain/5e59d3f9-d812-4598-8403-ec7e6d7c3503/scratch")
from ysc_builder import YscScript, joaat

# Static slots in policia_br.ysc
S_ACTIVE_CALL     = 0   # 0=none, 1=car chase, 2=moto chase, 3=armed robbery, 4=gang shootout, 5=reckless driver
S_AUTO_PATROL     = 1   # 0=off, 1=on (auto-dispatch every 45s)
S_ARRESTS         = 2   # completed callouts / arrests
S_NEXT_AUTO_TIME  = 3   # timer for next auto callout
S_LAST_WANTED_CHK = 4   # throttle wanted-level clear
S_SUS_PED_0       = 5
S_SUS_PED_1       = 6
S_SUS_PED_2       = 7
S_SUS_VEH         = 8
S_SUS_BLIP_0      = 9
S_SUS_BLIP_1      = 10
S_SUS_BLIP_2      = 11
S_SURRENDERED     = 12  # 1 if suspect surrendered (hands up)
S_BAILOUT_DONE    = 13  # 1 if driving suspect bailed out
S_CALL_START_TIME = 14
S_BK_VEH_0        = 15  # ground backup vehicle
S_BK_VEH_1        = 16  # air backup (Aguia heli)
S_BK_PED_0        = 17
S_BK_PED_1        = 18
S_BK_PED_2        = 19
S_BK_PED_3        = 20
S_BK_PED_4        = 21  # heli pilot
S_BK_PED_5        = 22  # heli gunner
S_BK_BLIP_0       = 23
S_BK_BLIP_1       = 24
S_COP_REL_GRP     = 25
S_CRIM_REL_GRP    = 26
S_CALL_POS_X      = 27
S_CALL_POS_Y      = 28
S_CALL_POS_Z      = 29
S_CALL_HEADING    = 30
S_LAST_TICK_CHK   = 31
S_CMD             = 32
S_ON_DUTY         = 33  # 1 = em servico, 0 = fora de servico (menu DP ativo)
S_MENU_OPEN       = 34  # 0 = fechado, 1 = menu nativo LSPDFR aberto
S_MENU_PAGE       = 35  # 0 = principal DP, 1 = vestiario, 2 = garagem
S_MENU_SEL        = 36  # indice selecionado
S_MENU_NAV_T      = 37  # timer debounce navegacao
S_DP_BLIP         = 38  # blip Delegacia Central
S_PH_MOVED        = 39  # 1 se celular foi movido por estar no carro
S_PH_ORIG_X       = 40  # X original do celular a pe
S_PH_ORIG_Y       = 41  # Y original do celular a pe
S_PH_ORIG_Z       = 42  # Z original do celular a pe
S_PM_HOLD_START   = 43  # GET_GAME_TIMER() quando PageDown (207) iniciou pulso
S_PARTNER_0       = 44  # Parceiro PM 1 (entra no carro do jogador)
S_PARTNER_1       = 45  # Parceiro PM 2 (banco traseiro)
S_PT_BLIP_0       = 46  # Blip Parceiro 1
S_PT_BLIP_1       = 47  # Blip Parceiro 2
S_STOPPED_PED     = 48  # Pedestre/criminoso abordado na rua (StopThePed)
S_PRISONER_PED    = 49  # Preso algemado sendo conduzido para a Delegacia
S_PRISONER_BLIP   = 50  # Blip do preso algemado
S_DP_DELIV_BLIP   = 51  # Blip + rota GPS de entrega na Delegacia
S_ESCORT_TICK     = 52  # Throttle de check de escolta
S_PM_STATE        = 53  # 0=aguardando pulso HI, 1=aguardando pulso LO (Base-8 -> 0..63!)
S_PM_HI           = 54  # Digito HI (0..7) do comando recebido
S_PM_GAP_T        = 55  # Timestamp do fim do pulso HI (timeout 1200ms)

STATIC_COUNT = 60

ALL_BR_VEHICLES = [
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

DP_EUP_PRESETS = [
    ("Farda: PMESP Patrulha",
     [(3, 0, 0), (4, 4, 0), (6, 24, 0), (7, 8, 0), (8, 10, 0), (9, 8, 0), (10, 1, 0), (11, 2, 1)],
     [(0, 1, 0)]),
    ("Farda: ROTA",
     [(3, 1, 0), (4, 4, 1), (6, 24, 0), (7, 8, 0), (8, 10, 1), (9, 8, 0), (10, 1, 1), (11, 10, 4)],
     [(0, 2, 1)]),
    ("Farda: BAEP / Forca Tatica",
     [(3, 1, 0), (4, 4, 1), (6, 24, 0), (7, 8, 1), (8, 11, 0), (9, 7, 4), (10, 2, 0), (11, 10, 0)],
     [(0, 17, 2)]),
    ("Farda: PRF Rodoviaria",
     [(3, 0, 0), (4, 7, 0), (6, 24, 0), (7, 8, 0), (8, 10, 0), (9, 4, 4), (10, 1, 0), (11, 2, 3)],
     [(0, 4, 0)]),
    ("Farda: Policia Civil SP",
     [(3, 1, 0), (4, 4, 1), (6, 24, 0), (7, 8, 1), (8, 11, 0), (9, 7, 0), (10, 2, 0), (11, 10, 0)],
     [(0, 2, 1)]),
    ("Farda: GARRA Tatico",
     [(3, 1, 0), (4, 4, 1), (6, 24, 0), (7, 8, 1), (8, 11, 0), (9, 7, 1), (10, 2, 0), (11, 10, 0)],
     [(0, 2, 1)]),
]

DP_GARAGE_VEHS = [
    ("Trailblazer PMESP",        "police"),
    ("Spin PMESP",               "police2"),
    ("Trailblazer ROTA / BAEP",  "police3"),
    ("Moto ROCAM (NC 750X)",     "policeb"),
    ("L200 PRF Rodoviaria",      "sheriff"),
    ("Renault Duster PMESP",     "policeold1"),
    ("S10 Tatica PM",            "policet"),
    ("Policia Federal / Civil",  "fbi"),
    ("Helicoptero Aguia",        "polmav"),
]

def build_pm_bit(bit_idx: int):
    s = YscScript(f"pm_b{bit_idx}", static_cnt=0)
    s.func("__MAIN", params=0, num_locals=0)
    s.native("NETWORK_SET_SCRIPT_IS_SAFE_FOR_NETWORK_GAME", 0, 0)
    s.push_int(4000)
    s.native("WAIT", 1, 0)
    s.native("TERMINATE_THIS_THREAD", 0, 0)
    s.ret(0, 0)
    return s.build_rsc7(verify=True)


def emit_log(s: YscScript, msg: str):
    s.push_int(168)
    s.push_int(18)
    s.push_str(msg)
    s.native("CPRINTLN", 3, 0)

def emit_notify_str(s: YscScript, msg: str):
    s.push_str(msg)
    s.call("__NOTIFY")

def emit_sub_str(s: YscScript, msg: str, ms: int = 5000):
    s.push_str(msg)
    s.push_int(ms)
    s.call("__SUBTITLE")

def build_policia_br():
    s = YscScript("policia_br", static_cnt=STATIC_COUNT)

    # =========================================================
    # ENTRYPOINT: __MAIN (must be at offset 0!)
    # =========================================================
    s.func("__MAIN", params=0, num_locals=4)
    # locals: 2 = now, 3 = cmd_k, 4 = tmp, 5 = tmp2
    s.native("NETWORK_SET_SCRIPT_IS_SAFE_FOR_NETWORK_GAME", 0, 0)
    emit_log(s, "PMBR: policia_br.ysc iniciado!")

    # Init statics
    s.push_int(0); s.store_static(S_ACTIVE_CALL)
    s.push_int(0); s.store_static(S_AUTO_PATROL)   # Manual by default — only start callouts when player chooses!
    s.push_int(0); s.store_static(S_ARRESTS)
    s.native("GET_GAME_TIMER", 0, 1)
    s.push_int(30000); s.iadd()
    s.store_static(S_NEXT_AUTO_TIME)
    s.push_int(0); s.store_static(S_LAST_WANTED_CHK)
    s.push_int(0); s.store_static(S_LAST_TICK_CHK)
    s.push_int(0); s.store_static(S_SURRENDERED)
    s.push_int(0); s.store_static(S_BAILOUT_DONE)
    s.push_int(1); s.store_static(S_ON_DUTY)
    s.push_int(0); s.store_static(S_MENU_OPEN)
    s.push_int(0); s.store_static(S_MENU_PAGE)
    s.push_int(0); s.store_static(S_MENU_SEL)
    s.push_int(0); s.store_static(S_MENU_NAV_T)
    s.push_int(0); s.store_static(S_PH_MOVED)
    s.push_int(0); s.store_static(S_PM_HOLD_START)
    s.push_int(0); s.store_static(S_PARTNER_0)
    s.push_int(0); s.store_static(S_PARTNER_1)
    s.push_int(0); s.store_static(S_PT_BLIP_0)
    s.push_int(0); s.store_static(S_PT_BLIP_1)
    s.push_int(0); s.store_static(S_STOPPED_PED)
    s.push_int(0); s.store_static(S_PRISONER_PED)
    s.push_int(0); s.store_static(S_PRISONER_BLIP)
    s.push_int(0); s.store_static(S_DP_DELIV_BLIP)
    s.push_int(0); s.store_static(S_ESCORT_TICK)
    s.push_int(0); s.store_static(S_PM_STATE)
    s.push_int(0); s.store_static(S_PM_HI)
    s.push_int(0); s.store_static(S_PM_GAP_T)

    # Create Police Station blip (Mission Row DP Central)
    s.push_float(428.0); s.push_float(-981.0); s.push_float(30.7)
    s.native("ADD_BLIP_FOR_COORD", 3, 1); s.store_static(S_DP_BLIP)
    s.load_static(S_DP_BLIP); s.push_int(60); s.native("SET_BLIP_SPRITE", 2, 0)
    s.load_static(S_DP_BLIP); s.push_int(3); s.native("SET_BLIP_COLOUR", 2, 0)
    s.load_static(S_DP_BLIP); s.push_int(0); s.native("SET_BLIP_AS_SHORT_RANGE", 2, 0)
    s.push_str("STRING"); s.native("BEGIN_TEXT_COMMAND_SET_BLIP_NAME", 1, 0)
    s.push_str("Delegacia PMESP (LSPDFR BR)"); s.native("ADD_TEXT_COMPONENT_SUBSTRING_PLAYER_NAME", 1, 0)
    s.load_static(S_DP_BLIP); s.native("END_TEXT_COMMAND_SET_BLIP_NAME", 1, 0)

    s.call("__SETUP_RELATIONS")
    s.call("__EQUIP_POLICE_KIT")

    # Enforce 0 wanted stars immediately
    s.push_int(0); s.native("SET_MAX_WANTED_LEVEL", 1, 0)
    s.native("PLAYER_ID", 0, 1); s.native("CLEAR_PLAYER_WANTED_LEVEL", 1, 0)
    s.native("PLAYER_ID", 0, 1); s.push_int(1); s.native("SET_POLICE_IGNORE_PLAYER", 2, 0)

    emit_notify_str(s, "~b~COPOM PM:~w~ Voce entrou em servico! Escolha ocorrencias em Celular > Ocorrencias COPOM ou botao PM.")
    emit_sub_str(s, "~b~MODO POLICIAL ATIVO~w~ - Patrulha manual (sem eventos automaticos). Abra Ocorrencias COPOM quando quiser!", 6000)

    # --- Main background loop ---
    lbl_loop = s.new_label("main_loop")
    s.label(lbl_loop)
    s.push_int(0)
    s.native("WAIT", 1, 0)

    # 1. Check 5-bit IPC command bus (pm_b0..pm_b4 -> 1..31)
    s.call("__READ_IPC")
    s.store_local(3)
    lbl_no_ipc = s.new_label("no_ipc")
    s.load_local(3)
    s.push_int(0)
    s.igt_jz(lbl_no_ipc)
    # Wait 1 frame so all IPC bits settle, re-read exact 5-bit value, clear bus, dispatch
    s.push_int(0)
    s.native("WAIT", 1, 0)
    s.call("__READ_IPC")
    s.store_local(3)
    for b in range(5):
        s.push_str(f"pm_b{b}")
        s.native("TERMINATE_ALL_SCRIPTS_WITH_THIS_NAME", 1, 0)
    s.load_local(3)
    s.call("__HANDLE_CMD")
    s.label(lbl_no_ipc)

    # 1b. Reliable single-wire PageDown (207) timed-pulse decoder for floating PM Overlay (all 10 actions!)
    s.call("__TICK_PM_PULSE")

    # 1c. Native LSPDFR Police Station Marker + Menu + Smart In-Car Phone + Prisoner Escort (60 FPS)
    s.call("__TICK_STATION_MENU")
    s.call("__TICK_PHONE_IN_CAR")
    s.call("__TICK_ESCORT")

    # 2. Periodic tick (every 250ms)
    s.native("GET_GAME_TIMER", 0, 1)
    s.store_local(2)
    s.load_local(2)
    s.load_static(S_LAST_TICK_CHK)
    s.isub()
    s.push_int(250)
    s.ige_jz(lbl_loop)
    s.load_local(2)
    s.store_static(S_LAST_TICK_CHK)

    # Only run police duty maintenance & callouts when ON DUTY
    s.load_static(S_ON_DUTY)
    s.jz(lbl_loop)

    # Keep police friendly & 0 wanted stars
    s.push_int(0); s.native("SET_MAX_WANTED_LEVEL", 1, 0)
    s.native("PLAYER_ID", 0, 1); s.native("CLEAR_PLAYER_WANTED_LEVEL", 1, 0)
    s.native("PLAYER_ID", 0, 1); s.push_int(1); s.native("SET_POLICE_IGNORE_PLAYER", 2, 0)

    # 3. Callout monitor or auto-patrol dispatch
    s.load_static(S_ACTIVE_CALL)
    s.push_int(0)
    lbl_check_auto = s.new_label("check_auto")
    s.igt_jz(lbl_check_auto)
    s.call("__TICK_CALLOUT")
    s.j(lbl_loop)

    s.label(lbl_check_auto)
    s.load_static(S_AUTO_PATROL)
    s.jz(lbl_loop)
    s.load_local(2)
    s.load_static(S_NEXT_AUTO_TIME)
    s.ige_jz(lbl_loop)
    # Don't dispatch while player is dead
    s.native("PLAYER_PED_ID", 0, 1)
    s.push_int(0)
    s.native("IS_ENTITY_DEAD", 2, 1)
    lbl_skip_disp = s.new_label("skip_disp")
    s.inot()
    s.jz(lbl_skip_disp)
    # Pick random callout 1..5
    s.push_int(1)
    s.push_int(6)
    s.native("GET_RANDOM_INT_IN_RANGE", 2, 1)
    s.call("__START_CALLOUT")
    s.label(lbl_skip_disp)
    s.j(lbl_loop)

    s.ret(0, 0)

    # =========================================================
    # __READ_IPC() -> returns 5-bit command 0..31 from pm_b0..pm_b4
    # locals: 2 = acc
    # =========================================================
    s.func("__READ_IPC", params=0, num_locals=1)
    s.push_int(0); s.store_local(2)
    for b in range(5):
        l_nb = s.new_label(f"ipc_nb{b}")
        s.push_hash(f"pm_b{b}")
        s.native("GET_NUMBER_OF_THREADS_RUNNING_THE_SCRIPT_WITH_THIS_HASH", 1, 1)
        s.push_int(0); s.igt_jz(l_nb)
        s.load_local(2); s.push_int(1 << b); s.ior(); s.store_local(2)
        s.label(l_nb)
    s.load_local(2)
    s.ret(0, 1)

    # =========================================================
    # __NOTIFY(msg: local 0)
    # =========================================================
    s.func("__NOTIFY", params=1, num_locals=0)
    s.push_int(168); s.push_int(18); s.push_str("PMBR: "); s.load_local(0)
    s.native("CPRINTLN", 4, 0)
    s.push_str("STRING")
    s.native("BEGIN_TEXT_COMMAND_THEFEED_POST", 1, 0)
    s.load_local(0)
    s.native("ADD_TEXT_COMPONENT_SUBSTRING_PLAYER_NAME", 1, 0)
    s.push_int(0); s.push_int(1)
    s.native("END_TEXT_COMMAND_THEFEED_POST_TICKER", 2, 1)
    s.drop()
    s.ret(1, 0)

    # =========================================================
    # __SUBTITLE(msg: local 0, ms: local 1)
    # =========================================================
    s.func("__SUBTITLE", params=2, num_locals=0)
    s.push_str("STRING")
    s.native("BEGIN_TEXT_COMMAND_PRINT", 1, 0)
    s.load_local(0)
    s.native("ADD_TEXT_COMPONENT_SUBSTRING_PLAYER_NAME", 1, 0)
    s.load_local(1)
    s.push_int(1)
    s.native("END_TEXT_COMMAND_PRINT", 2, 0)
    s.ret(2, 0)

    # =========================================================
    # __SOUND(name: local 0, set: local 1)
    # =========================================================
    s.func("__SOUND", params=2, num_locals=0)
    s.push_int(-1)
    s.load_local(0)
    s.load_local(1)
    s.push_int(1)
    s.native("PLAY_SOUND_FRONTEND", 4, 0)
    s.ret(2, 0)

    # =========================================================
    # __LOAD_MODEL(hash: local 0) -> returns 1 if loaded else 0
    # locals: 3 = deadline
    # =========================================================
    s.func("__LOAD_MODEL", params=1, num_locals=1)
    s.load_local(0)
    s.native("IS_MODEL_VALID", 1, 1)
    lbl_lm_fail = s.new_label("lm_fail")
    s.jz(lbl_lm_fail)
    s.load_local(0)
    s.native("IS_MODEL_IN_CDIMAGE", 1, 1)
    s.jz(lbl_lm_fail)

    s.load_local(0)
    s.native("REQUEST_MODEL", 1, 0)
    s.native("GET_GAME_TIMER", 0, 1)
    s.push_int(6000)
    s.iadd()
    s.store_local(3)

    lbl_lm_wait = s.new_label("lm_wait")
    lbl_lm_done = s.new_label("lm_done")
    s.label(lbl_lm_wait)
    s.load_local(0)
    s.native("HAS_MODEL_LOADED", 1, 1)
    s.inot()
    s.jz(lbl_lm_done)
    s.native("GET_GAME_TIMER", 0, 1)
    s.load_local(3)
    s.ilt_jz(lbl_lm_done)
    s.push_int(0)
    s.native("WAIT", 1, 0)
    s.j(lbl_lm_wait)

    s.label(lbl_lm_done)
    s.load_local(0)
    s.native("HAS_MODEL_LOADED", 1, 1)
    s.ret(1, 1)

    s.label(lbl_lm_fail)
    s.push_int(0)
    s.ret(1, 1)

    # =========================================================
    # __SETUP_RELATIONS()
    # =========================================================
    s.func("__SETUP_RELATIONS", params=0, num_locals=0)
    s.push_str("PMBR_ALLY"); s.addr_static(S_COP_REL_GRP)
    s.native("ADD_RELATIONSHIP_GROUP", 2, 1); s.drop()
    s.push_str("PMBR_CRIM"); s.addr_static(S_CRIM_REL_GRP)
    s.native("ADD_RELATIONSHIP_GROUP", 2, 1); s.drop()

    # Allies love Player & Cop (0 = Companion)
    for g1, g2, rel in [
        ("S_COP", "PLAYER", 0), ("PLAYER", "S_COP", 0),
        ("S_COP", "COP", 0), ("COP", "S_COP", 0),
        ("S_COP", "S_CRIM", 5), ("S_CRIM", "S_COP", 5),
        ("S_CRIM", "PLAYER", 5), ("S_CRIM", "COP", 5),
        ("COP", "S_CRIM", 5),
    ]:
        s.push_int(rel)
        if g1 == "S_COP": s.load_static(S_COP_REL_GRP)
        elif g1 == "S_CRIM": s.load_static(S_CRIM_REL_GRP)
        else: s.push_hash(g1)
        if g2 == "S_COP": s.load_static(S_COP_REL_GRP)
        elif g2 == "S_CRIM": s.load_static(S_CRIM_REL_GRP)
        else: s.push_hash(g2)
        s.native("SET_RELATIONSHIP_BETWEEN_GROUPS", 3, 0)
    s.ret(0, 0)

    # =========================================================
    # __EQUIP_POLICE_KIT()
    # locals: 2 = ped
    # =========================================================
    s.func("__EQUIP_POLICE_KIT", params=0, num_locals=1)
    s.native("PLAYER_PED_ID", 0, 1); s.store_local(2)
    s.load_local(2); s.push_int(0); s.native("IS_ENTITY_DEAD", 2, 1)
    lbl_kit_end = s.new_label("kit_end")
    s.inot(); s.jz(lbl_kit_end)
    for wname, ammo, equip in [
        ("WEAPON_NIGHTSTICK", 1, 0),
        ("WEAPON_FLASHLIGHT", 1, 0),
        ("WEAPON_STUNGUN", 1, 0),
        ("WEAPON_PUMPSHOTGUN", 64, 0),
        ("WEAPON_CARBINERIFLE", 240, 0),
        ("WEAPON_COMBATPISTOL", 120, 1),
    ]:
        s.load_local(2); s.push_hash(wname); s.push_int(ammo); s.push_int(0); s.push_int(equip)
        s.native("GIVE_WEAPON_TO_PED", 5, 0)
    s.load_local(2); s.push_int(100); s.native("SET_PED_ARMOUR", 2, 0)
    s.load_local(2); s.load_local(2); s.native("GET_ENTITY_MAX_HEALTH", 1, 1); s.push_int(0)
    s.native("SET_ENTITY_HEALTH", 3, 0)
    s.label(lbl_kit_end)
    s.ret(0, 0)

    # =========================================================
    # __RELEASE_BLIP(static_idx: local 0) -> no! simpler: __CLEAR_BLIP_VAL(blip_val)
    # Wait: REMOVE_BLIP takes POINTER! So write inline helpers for fixed statics!
    # =========================================================
    def emit_remove_blip_static(st_idx):
        l_skip = s.new_label("rmb")
        s.load_static(st_idx)
        s.native("DOES_BLIP_EXIST", 1, 1)
        s.jz(l_skip)
        s.addr_static(st_idx)
        s.native("REMOVE_BLIP", 1, 0)
        s.label(l_skip)
        s.push_int(0); s.store_static(st_idx)

    def emit_release_ped_static(st_idx):
        l_skip = s.new_label("relp")
        s.load_static(st_idx)
        s.native("DOES_ENTITY_EXIST", 1, 1)
        s.jz(l_skip)
        s.addr_static(st_idx)
        s.native("SET_PED_AS_NO_LONGER_NEEDED", 1, 0)
        s.label(l_skip)
        s.push_int(0); s.store_static(st_idx)

    def emit_release_veh_static(st_idx):
        l_skip = s.new_label("relv")
        s.load_static(st_idx)
        s.native("DOES_ENTITY_EXIST", 1, 1)
        s.jz(l_skip)
        s.addr_static(st_idx)
        s.native("SET_VEHICLE_AS_NO_LONGER_NEEDED", 1, 0)
        s.label(l_skip)
        s.push_int(0); s.store_static(st_idx)

    # =========================================================
    # __CLEANUP_CALLOUT()
    # =========================================================
    s.func("__CLEANUP_CALLOUT", params=0, num_locals=0)
    for b_st in (S_SUS_BLIP_0, S_SUS_BLIP_1, S_SUS_BLIP_2):
        emit_remove_blip_static(b_st)
    for p_st in (S_SUS_PED_0, S_SUS_PED_1, S_SUS_PED_2):
        emit_release_ped_static(p_st)
    emit_release_veh_static(S_SUS_VEH)
    s.push_int(0); s.store_static(S_ACTIVE_CALL)
    s.push_int(0); s.store_static(S_SURRENDERED)
    s.push_int(0); s.store_static(S_BAILOUT_DONE)
    s.ret(0, 0)

    # =========================================================
    # __CLEANUP_BACKUP()
    # =========================================================
    s.func("__CLEANUP_BACKUP", params=0, num_locals=0)
    for b_st in (S_BK_BLIP_0, S_BK_BLIP_1, S_PT_BLIP_0, S_PT_BLIP_1):
        emit_remove_blip_static(b_st)
    for p_st in (S_BK_PED_0, S_BK_PED_1, S_BK_PED_2, S_BK_PED_3, S_BK_PED_4, S_BK_PED_5, S_PARTNER_0, S_PARTNER_1):
        emit_release_ped_static(p_st)
    for v_st in (S_BK_VEH_0, S_BK_VEH_1):
        emit_release_veh_static(v_st)
    s.ret(0, 0)

    # =========================================================
    # __FIND_ROAD_POINT(dist_f: local 0)
    # Finds a road node dist_f meters away from player in a random cardinal/diagonal dir
    # Stores result in S_CALL_POS_X/Y/Z and S_CALL_HEADING.
    # locals: 3..5 = player pos (x,y,z), 6 = dir_idx, 7 = dx, 8 = dy, 9..11 = out_pos, 12 = out_h
    # =========================================================
    s.func("__FIND_ROAD_POINT", params=1, num_locals=10)
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(1)
    s.native("GET_ENTITY_COORDS", 2, 3)
    s.store_vec3_local(3)

    s.push_int(0); s.push_int(8)
    s.native("GET_RANDOM_INT_IN_RANGE", 2, 1)
    s.store_local(6)

    # Compute (dx, dy) for 8 directions scaled by local 0 (dist_f)
    dirs = [
        ( 1.0,  0.0), ( 0.7,  0.7), ( 0.0,  1.0), (-0.7,  0.7),
        (-1.0,  0.0), (-0.7, -0.7), ( 0.0, -1.0), ( 0.7, -0.7),
    ]
    dir_lbls = [s.new_label(f"dir{i}") for i in range(8)]
    lbl_dir_done = s.new_label("dir_done")
    s.load_local(6)
    s.switch([(i, dir_lbls[i]) for i in range(8)])
    s.j(dir_lbls[0])
    for i, (cx, cy) in enumerate(dirs):
        s.label(dir_lbls[i])
        s.load_local(0); s.push_float(cx); s.fmul(); s.store_local(7)
        s.load_local(0); s.push_float(cy); s.fmul(); s.store_local(8)
        s.j(lbl_dir_done)
    s.label(lbl_dir_done)

    # tx = px + dx, ty = py + dy, tz = pz
    s.load_local(3); s.load_local(7); s.fadd()
    s.load_local(4); s.load_local(8); s.fadd()
    s.load_local(5)
    s.addr_local(9)
    s.addr_local(12)
    s.push_int(1)
    s.push_float(3.0)
    s.push_int(0)
    s.native("GET_CLOSEST_VEHICLE_NODE_WITH_HEADING", 8, 1)
    lbl_node_ok = s.new_label("node_ok")
    lbl_node_end = s.new_label("node_end")
    s.jz(lbl_node_ok)
    # Found road node -> copy to statics
    s.load_local(9);  s.store_static(S_CALL_POS_X)
    s.load_local(10); s.store_static(S_CALL_POS_Y)
    s.load_local(11); s.store_static(S_CALL_POS_Z)
    s.load_local(12); s.store_static(S_CALL_HEADING)
    s.j(lbl_node_end)

    s.label(lbl_node_ok)
    # Fallback: target offset directly
    s.load_local(3); s.load_local(7); s.fadd(); s.store_static(S_CALL_POS_X)
    s.load_local(4); s.load_local(8); s.fadd(); s.store_static(S_CALL_POS_Y)
    s.load_local(5); s.push_float(1.0); s.fadd(); s.store_static(S_CALL_POS_Z)
    s.push_float(0.0); s.store_static(S_CALL_HEADING)

    s.label(lbl_node_end)
    s.ret(1, 0)

    # =========================================================
    # __MAKE_SUSPECT_BLIP(ped: local 0, with_route: local 1) -> returns blip
    # locals: 4 = blip
    # =========================================================
    s.func("__MAKE_SUSPECT_BLIP", params=2, num_locals=1)
    s.load_local(0)
    s.native("ADD_BLIP_FOR_ENTITY", 1, 1)
    s.store_local(4)
    s.load_local(4); s.push_int(1); s.native("SET_BLIP_COLOUR", 2, 0)   # Red
    s.load_local(4); s.push_float(0.95); s.native("SET_BLIP_SCALE", 2, 0)
    s.load_local(4); s.push_int(1); s.native("SET_BLIP_FLASHES", 2, 0)
    lbl_no_rt = s.new_label("no_rt")
    s.load_local(1); s.jz(lbl_no_rt)
    s.load_local(4); s.push_int(1); s.native("SET_BLIP_ROUTE", 2, 0)
    s.label(lbl_no_rt)
    s.push_str("STRING"); s.native("BEGIN_TEXT_COMMAND_SET_BLIP_NAME", 1, 0)
    s.push_str("Suspeito (COPOM)"); s.native("ADD_TEXT_COMPONENT_SUBSTRING_PLAYER_NAME", 1, 0)
    s.load_local(4); s.native("END_TEXT_COMMAND_SET_BLIP_NAME", 1, 0)
    s.load_local(4)
    s.ret(2, 1)

    # =========================================================
    # __START_CALLOUT(ctype: local 0)
    # locals: 3=veh_hash, 4=ped_hash, 5=veh, 6=ped, 7=rnd, 8=wep_hash, 9=speed_f
    # =========================================================
    s.func("__START_CALLOUT", params=1, num_locals=7)
    s.call("__CLEANUP_CALLOUT")

    # Play police dispatch sound
    s.push_str("Event_Start_Text"); s.push_str("GTAO_FM_Events_Soundset"); s.call("__SOUND")

    # Distance: 150m for on-foot (3, 4), 210m for vehicle pursuits (1, 2, 5)
    lbl_foot_dist = s.new_label("foot_dist")
    lbl_dist_ok = s.new_label("dist_ok")
    s.load_local(0); s.push_int(3); s.ieq()
    s.load_local(0); s.push_int(4); s.ieq()
    s.ior()
    s.jz(lbl_foot_dist)
    s.push_float(145.0); s.call("__FIND_ROAD_POINT")
    s.j(lbl_dist_ok)
    s.label(lbl_foot_dist)
    s.push_float(210.0); s.call("__FIND_ROAD_POINT")
    s.label(lbl_dist_ok)

    s.load_local(0); s.store_static(S_ACTIVE_CALL)
    s.native("GET_GAME_TIMER", 0, 1); s.store_static(S_CALL_START_TIME)
    s.push_int(0); s.store_static(S_SURRENDERED)
    s.push_int(0); s.store_static(S_BAILOUT_DONE)

    # Switch by ctype 1..5
    l_c1 = s.new_label("call_car")
    l_c2 = s.new_label("call_moto")
    l_c3 = s.new_label("call_rob")
    l_c4 = s.new_label("call_gang")
    l_c5 = s.new_label("call_reckless")
    l_veh_common = s.new_label("call_veh_common")
    l_call_end = s.new_label("call_end")

    s.load_local(0)
    s.switch([(1, l_c1), (2, l_c2), (3, l_c3), (4, l_c4), (5, l_c5)])
    s.j(l_c1)

    # --- TYPE 1: Perseguicao Carro Roubado ---
    s.label(l_c1)
    s.push_int(0); s.push_int(4); s.native("GET_RANDOM_INT_IN_RANGE", 2, 1); s.store_local(7)
    car_lbls = [s.new_label(f"car{i}") for i in range(4)]
    car_done = s.new_label("car_done")
    s.load_local(7); s.switch([(i, car_lbls[i]) for i in range(4)]); s.j(car_lbls[0])
    for i, cname in enumerate(["sultan", "dominator", "buffalo", "elegy2"]):
        s.label(car_lbls[i]); s.push_hash(cname); s.store_local(3); s.j(car_done)
    s.label(car_done)
    s.push_hash("g_m_y_mexgoon_01"); s.store_local(4)
    s.push_hash("WEAPON_PISTOL"); s.store_local(8)
    s.push_float(44.0); s.store_local(9)
    emit_notify_str(s, "~r~COPOM:~w~ Veiculo roubado em fuga! Intercepte o suspeito!")
    emit_sub_str(s, "~r~PERSEGUICAO:~w~ Carro roubado na rota vermelha. Bloqueie ou mire para render!", 6000)
    s.j(l_veh_common)

    # --- TYPE 2: Fuga em Moto (ROCAM) ---
    s.label(l_c2)
    s.push_int(0); s.push_int(3); s.native("GET_RANDOM_INT_IN_RANGE", 2, 1); s.store_local(7)
    moto_lbls = [s.new_label(f"moto{i}") for i in range(3)]
    moto_done = s.new_label("moto_done")
    s.load_local(7); s.switch([(i, moto_lbls[i]) for i in range(3)]); s.j(moto_lbls[0])
    for i, mname in enumerate(["bati", "akuma", "pcj"]):
        s.label(moto_lbls[i]); s.push_hash(mname); s.store_local(3); s.j(moto_done)
    s.label(moto_done)
    s.push_hash("g_m_y_lost_01"); s.store_local(4)
    s.push_hash("WEAPON_PISTOL"); s.store_local(8)
    s.push_float(46.0); s.store_local(9)
    emit_notify_str(s, "~r~COPOM (ROCAM):~w~ Moto em fuga em alta velocidade!")
    emit_sub_str(s, "~r~FUGA DE MOTO:~w~ Acompanhe pela rota vermelha no GPS!", 6000)
    s.j(l_veh_common)

    # --- TYPE 5: Motorista Perigoso ---
    s.label(l_c5)
    s.push_int(0); s.push_int(3); s.native("GET_RANDOM_INT_IN_RANGE", 2, 1); s.store_local(7)
    rk_lbls = [s.new_label(f"rk{i}") for i in range(3)]
    rk_done = s.new_label("rk_done")
    s.load_local(7); s.switch([(i, rk_lbls[i]) for i in range(3)]); s.j(rk_lbls[0])
    for i, rname in enumerate(["baller", "oracle", "fugitive"]):
        s.label(rk_lbls[i]); s.push_hash(rname); s.store_local(3); s.j(rk_done)
    s.label(rk_done)
    s.push_hash("a_m_y_stbla_01"); s.store_local(4)
    s.push_hash("WEAPON_PISTOL"); s.store_local(8)
    s.push_float(38.0); s.store_local(9)
    emit_notify_str(s, "~r~COPOM:~w~ Motorista embriagado / direcao perigosa! Aborde o veiculo.")
    emit_sub_str(s, "~r~ABORDAGEM:~w~ Intercepte o veiculo suspeito na rota vermelha!", 6000)
    s.j(l_veh_common)

    # --- Common Vehicle Pursuit Spawner (types 1, 2, 5) ---
    s.label(l_veh_common)
    l_call_fail = s.new_label("call_fail")
    s.load_local(3); s.call("__LOAD_MODEL"); s.jz(l_call_fail)
    s.load_local(4); s.call("__LOAD_MODEL"); s.jz(l_call_fail)

    s.load_local(3)
    s.load_static(S_CALL_POS_X); s.load_static(S_CALL_POS_Y); s.load_static(S_CALL_POS_Z)
    s.load_static(S_CALL_HEADING)
    s.push_int(1); s.push_int(1); s.push_int(0)
    s.native("CREATE_VEHICLE", 8, 1)
    s.store_local(5)
    s.load_local(5); s.store_static(S_SUS_VEH)
    s.load_local(5); s.push_int(1); s.push_int(1); s.native("SET_ENTITY_AS_MISSION_ENTITY", 3, 0)
    s.load_local(5); s.push_float(5.0); s.native("SET_VEHICLE_ON_GROUND_PROPERLY", 2, 1); s.drop()
    s.load_local(5); s.push_int(1); s.push_int(1); s.push_int(0); s.native("SET_VEHICLE_ENGINE_ON", 4, 0)

    # Spawn driver inside vehicle
    s.load_local(5); s.push_int(26); s.load_local(4); s.push_int(-1); s.push_int(1); s.push_int(1)
    s.native("CREATE_PED_INSIDE_VEHICLE", 6, 1)
    s.store_local(6)
    s.load_local(6); s.store_static(S_SUS_PED_0)
    s.load_local(6); s.push_int(1); s.push_int(1); s.native("SET_ENTITY_AS_MISSION_ENTITY", 3, 0)
    s.load_local(6); s.push_int(1); s.native("SET_BLOCKING_OF_NON_TEMPORARY_EVENTS", 2, 0)
    s.load_local(6); s.push_int(1); s.native("SET_PED_KEEP_TASK", 2, 0)
    s.load_local(6); s.load_static(S_CRIM_REL_GRP); s.native("SET_PED_RELATIONSHIP_GROUP_HASH", 2, 0)
    s.load_local(6); s.load_local(8); s.push_int(60); s.push_int(0); s.push_int(0); s.native("GIVE_WEAPON_TO_PED", 5, 0)

    # Start fleeing at high speed (reckless driving flags 786988 = 0xC022C)
    s.load_local(5); s.push_float(16.0); s.native("SET_VEHICLE_FORWARD_SPEED", 2, 0)
    s.load_local(6); s.load_local(5); s.load_local(9); s.push_int(786988)
    s.native("TASK_VEHICLE_DRIVE_WANDER", 4, 0)

    # Blip + route
    s.load_local(6); s.push_int(1); s.call("__MAKE_SUSPECT_BLIP"); s.store_static(S_SUS_BLIP_0)

    s.load_local(3); s.native("SET_MODEL_AS_NO_LONGER_NEEDED", 1, 0)
    s.load_local(4); s.native("SET_MODEL_AS_NO_LONGER_NEEDED", 1, 0)
    s.j(l_call_end)

    # --- TYPE 3: Assalto / Suspeito Armado a Pe ---
    s.label(l_c3)
    s.push_hash("g_m_y_ballaeast_01"); s.store_local(4)
    s.load_local(4); s.call("__LOAD_MODEL"); s.jz(l_call_fail)
    s.push_int(26); s.load_local(4)
    s.load_static(S_CALL_POS_X); s.load_static(S_CALL_POS_Y); s.load_static(S_CALL_POS_Z)
    s.load_static(S_CALL_HEADING); s.push_int(1); s.push_int(1)
    s.native("CREATE_PED", 8, 1); s.store_local(6)
    s.load_local(6); s.store_static(S_SUS_PED_0)
    s.load_local(6); s.push_int(1); s.push_int(1); s.native("SET_ENTITY_AS_MISSION_ENTITY", 3, 0)
    s.load_local(6); s.load_static(S_CRIM_REL_GRP); s.native("SET_PED_RELATIONSHIP_GROUP_HASH", 2, 0)
    s.load_local(6); s.push_hash("WEAPON_PISTOL"); s.push_int(120); s.push_int(0); s.push_int(1); s.native("GIVE_WEAPON_TO_PED", 5, 0)
    s.load_local(6); s.push_int(30); s.native("SET_PED_ACCURACY", 2, 0)
    s.load_local(6); s.push_int(46); s.push_int(1); s.native("SET_PED_COMBAT_ATTRIBUTES", 3, 0)
    s.load_local(6); s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.push_int(16); s.native("TASK_COMBAT_PED", 4, 0)
    s.load_local(6); s.push_int(1); s.call("__MAKE_SUSPECT_BLIP"); s.store_static(S_SUS_BLIP_0)
    s.load_local(4); s.native("SET_MODEL_AS_NO_LONGER_NEEDED", 1, 0)
    emit_notify_str(s, "~r~COPOM:~w~ Assalto a mao armada em andamento! Aproxime-se com cautela!")
    emit_sub_str(s, "~r~ASSALTO:~w~ Suspeito armado na rota vermelha. Mire para render ou neutralize!", 6000)
    s.j(l_call_end)

    # --- TYPE 4: Tiroteio / Gangue Armada (3 suspeitos!) ---
    s.label(l_c4)
    s.push_hash("g_m_y_famca_01"); s.store_local(4)
    s.load_local(4); s.call("__LOAD_MODEL"); s.jz(l_call_fail)
    for idx, (st_ped, st_blip, dx, dy, route_flag) in enumerate([
        (S_SUS_PED_0, S_SUS_BLIP_0, 0.0,  0.0, 1),
        (S_SUS_PED_1, S_SUS_BLIP_1, 3.0,  2.0, 0),
        (S_SUS_PED_2, S_SUS_BLIP_2, -3.0, 2.0, 0),
    ]):
        s.push_int(26); s.load_local(4)
        s.load_static(S_CALL_POS_X); s.push_float(dx); s.fadd()
        s.load_static(S_CALL_POS_Y); s.push_float(dy); s.fadd()
        s.load_static(S_CALL_POS_Z)
        s.load_static(S_CALL_HEADING); s.push_int(1); s.push_int(1)
        s.native("CREATE_PED", 8, 1); s.store_local(6)
        s.load_local(6); s.store_static(st_ped)
        s.load_local(6); s.push_int(1); s.push_int(1); s.native("SET_ENTITY_AS_MISSION_ENTITY", 3, 0)
        s.load_local(6); s.load_static(S_CRIM_REL_GRP); s.native("SET_PED_RELATIONSHIP_GROUP_HASH", 2, 0)
        wep = "WEAPON_MICROSMG" if idx == 0 else "WEAPON_PISTOL"
        s.load_local(6); s.push_hash(wep); s.push_int(180); s.push_int(0); s.push_int(1); s.native("GIVE_WEAPON_TO_PED", 5, 0)
        s.load_local(6); s.push_int(28); s.native("SET_PED_ACCURACY", 2, 0)
        s.load_local(6); s.push_int(46); s.push_int(1); s.native("SET_PED_COMBAT_ATTRIBUTES", 3, 0)
        s.load_local(6); s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.push_int(16); s.native("TASK_COMBAT_PED", 4, 0)
        s.load_local(6); s.push_int(route_flag); s.call("__MAKE_SUSPECT_BLIP"); s.store_static(st_blip)
    s.load_local(4); s.native("SET_MODEL_AS_NO_LONGER_NEEDED", 1, 0)
    emit_notify_str(s, "~r~COPOM (CODIGO 3):~w~ Tiroteio com gangue armada! 3 suspeitos no local!")
    emit_sub_str(s, "~r~TIROTEIO:~w~ Gangue fortemente armada! Chame Reforco PM ou Aguia no celular!", 6000)
    s.j(l_call_end)

    s.label(l_call_fail)
    s.push_int(0); s.store_static(S_ACTIVE_CALL)
    emit_notify_str(s, "~y~COPOM:~w~ Nao foi possivel carregar modelo da ocorrencia.")

    s.label(l_call_end)
    s.ret(1, 0)

    # =========================================================
    # __GET_FIRST_ALIVE_SUSPECT() -> returns ped handle or 0
    # =========================================================
    s.func("__GET_FIRST_ALIVE_SUSPECT", params=0, num_locals=0)
    for p_st in (S_SUS_PED_0, S_SUS_PED_1, S_SUS_PED_2):
        l_nxt = s.new_label("gfa")
        s.load_static(p_st); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(l_nxt)
        s.load_static(p_st); s.push_int(0); s.native("IS_ENTITY_DEAD", 2, 1); s.inot(); s.jz(l_nxt)
        s.load_static(p_st); s.ret(0, 1)
        s.label(l_nxt)
    s.push_int(0)
    s.ret(0, 1)

    # =========================================================
    # __DIST_TO_PLAYER(ent: local 0) -> returns float distance
    # locals: 3..5 = ppos, 6..8 = epos
    # =========================================================
    s.func("__DIST_TO_PLAYER", params=1, num_locals=6)
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(1); s.native("GET_ENTITY_COORDS", 2, 3); s.store_vec3_local(3)
    s.load_local(0); s.push_int(1); s.native("GET_ENTITY_COORDS", 2, 3); s.store_vec3_local(6)
    s.load_vec3_local(3)
    s.load_vec3_local(6)
    s.push_int(1)
    s.native("GET_DISTANCE_BETWEEN_COORDS", 7, 1)
    s.ret(1, 1)

    # =========================================================
    # __TICK_CALLOUT()
    # locals: 2=alive_cnt, 3=sus, 4=dist_f, 5=spd_f
    # =========================================================
    s.func("__TICK_CALLOUT", params=0, num_locals=4)
    s.push_int(0); s.store_local(2)

    # Check each of the 3 suspect slots: remove blip if dead, count alive
    for p_st, b_st in [(S_SUS_PED_0, S_SUS_BLIP_0), (S_SUS_PED_1, S_SUS_BLIP_1), (S_SUS_PED_2, S_SUS_BLIP_2)]:
        l_skip = s.new_label("tc_p")
        l_alive = s.new_label("tc_al")
        s.load_static(p_st); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(l_skip)
        s.load_static(p_st); s.push_int(0); s.native("IS_ENTITY_DEAD", 2, 1)
        s.jz(l_alive)
        # Dead -> remove blip!
        emit_remove_blip_static(b_st)
        s.j(l_skip)
        s.label(l_alive)
        s.load_local(2); s.push_int(1); s.iadd(); s.store_local(2)
        s.label(l_skip)

    # If alive_cnt == 0 -> CALLOUT COMPLETE!
    lbl_still_alive = s.new_label("still_alive")
    s.load_local(2); s.push_int(0); s.ieq_jz(lbl_still_alive)
    s.load_static(S_ARRESTS); s.push_int(1); s.iadd(); s.store_static(S_ARRESTS)
    s.push_str("SELECT"); s.push_str("HUD_FRONTEND_DEFAULT_SOUNDSET"); s.call("__SOUND")
    s.call("__CLEANUP_CALLOUT")
    s.native("GET_GAME_TIMER", 0, 1); s.push_int(45000); s.iadd(); s.store_static(S_NEXT_AUTO_TIME)
    emit_notify_str(s, "~g~COPOM:~w~ Ocorrencia concluida com sucesso! Bom trabalho, oficial!")
    emit_sub_str(s, "~g~OCORRENCIA CONCLUIDA!~w~ Aguarde proximo chamado ou inicie no celular.", 5000)
    s.ret(0, 0)

    s.label(lbl_still_alive)
    s.call("__GET_FIRST_ALIVE_SUSPECT"); s.store_local(3)
    lbl_tc_end = s.new_label("tc_end")
    s.load_local(3); s.jz(lbl_tc_end)

    s.load_local(3); s.call("__DIST_TO_PLAYER"); s.store_local(4)

    # Check if escaped (> 750m)
    lbl_not_esc = s.new_label("not_esc")
    s.load_local(4); s.push_float(750.0); s.fgt(); s.jz(lbl_not_esc)
    s.call("__CLEANUP_CALLOUT")
    s.native("GET_GAME_TIMER", 0, 1); s.push_int(35000); s.iadd(); s.store_static(S_NEXT_AUTO_TIME)
    emit_notify_str(s, "~y~COPOM:~w~ Suspeito fugiu do perimetro. Ocorrencia encerrada.")
    s.ret(0, 0)
    s.label(lbl_not_esc)

    # Vehicle pursuit bailout: if suspect in vehicle, dist < 24m, speed < 2.2, not yet bailed out -> bail out & flee on foot!
    lbl_no_bail = s.new_label("no_bail")
    s.load_static(S_BAILOUT_DONE); s.push_int(0); s.ieq_jz(lbl_no_bail)
    s.load_static(S_SUS_VEH); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(lbl_no_bail)
    s.load_local(3); s.load_static(S_SUS_VEH); s.push_int(0); s.native("IS_PED_IN_VEHICLE", 3, 1); s.jz(lbl_no_bail)
    s.load_local(4); s.push_float(24.0); s.flt(); s.jz(lbl_no_bail)
    s.load_static(S_SUS_VEH); s.native("GET_ENTITY_SPEED", 1, 1); s.store_local(5)
    s.load_local(5); s.push_float(2.2); s.flt(); s.jz(lbl_no_bail)
    # Only bail out if callout has been running >= 5s (so they don't bail at spawn)
    s.native("GET_GAME_TIMER", 0, 1); s.load_static(S_CALL_START_TIME); s.isub()
    s.push_int(5000); s.igt_jz(lbl_no_bail)
    s.push_int(1); s.store_static(S_BAILOUT_DONE)
    s.load_local(3); s.load_static(S_SUS_VEH); s.push_int(0); s.native("TASK_LEAVE_VEHICLE", 3, 0)
    s.push_int(350); s.native("WAIT", 1, 0)
    s.load_local(3); s.native("PLAYER_PED_ID", 0, 1); s.push_float(200.0); s.push_int(-1); s.push_int(0); s.push_int(0)
    s.native("TASK_SMART_FLEE_PED", 6, 0)
    emit_sub_str(s, "~y~Suspeito abandonou o veiculo!~w~ Mire a arma nele para dar voz de prisao!", 5000)
    s.label(lbl_no_bail)

    # Auto-surrender when player aims directly at suspect within 22m!
    lbl_no_aim = s.new_label("no_aim")
    s.load_static(S_SURRENDERED); s.push_int(0); s.ieq_jz(lbl_no_aim)
    s.load_local(4); s.push_float(22.0); s.flt(); s.jz(lbl_no_aim)
    s.native("PLAYER_ID", 0, 1); s.load_local(3)
    s.native("IS_PLAYER_FREE_AIMING_AT_ENTITY", 2, 1); s.jz(lbl_no_aim)
    s.call("__CMD_SURRENDER")
    s.label(lbl_no_aim)

    # Keep surrendered suspect standing with hands up so player can walk up and FRISK before arresting!
    s.label(lbl_tc_end)
    s.ret(0, 0)

    # =========================================================
    # __CMD_SURRENDER() — Dar Voz de Prisao (StopThePed: callout suspects OR any nearby NPC!)
    # locals: 2=did_any, 3=ped, 4=veh, 5=dist, 6..8=ppos, 9=closest
    # =========================================================
    s.func("__CMD_SURRENDER", params=0, num_locals=8)
    s.push_int(0); s.store_local(2)
    for p_st in (S_SUS_PED_0, S_SUS_PED_1, S_SUS_PED_2):
        l_nxt = s.new_label("sur_n")
        s.load_static(p_st); s.store_local(3)
        s.load_local(3); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(l_nxt)
        s.load_local(3); s.push_int(0); s.native("IS_ENTITY_DEAD", 2, 1); s.inot(); s.jz(l_nxt)
        s.load_local(3); s.call("__DIST_TO_PLAYER"); s.store_local(5)
        s.load_local(5); s.push_float(55.0); s.flt(); s.jz(l_nxt)

        l_onfoot = s.new_label("sur_of")
        s.load_local(3); s.push_int(0); s.native("IS_PED_IN_ANY_VEHICLE", 2, 1); s.jz(l_onfoot)
        s.load_local(3); s.push_int(0); s.native("GET_VEHICLE_PED_IS_IN", 2, 1); s.store_local(4)
        s.load_local(4); s.push_float(0.0); s.native("SET_VEHICLE_FORWARD_SPEED", 2, 0)
        s.load_local(3); s.load_local(4); s.push_int(16); s.native("TASK_LEAVE_VEHICLE", 3, 0)
        s.push_int(250); s.native("WAIT", 1, 0)
        s.label(l_onfoot)

        s.load_local(3); s.native("CLEAR_PED_TASKS_IMMEDIATELY", 1, 0)
        s.load_local(3); s.push_int(1); s.native("REMOVE_ALL_PED_WEAPONS", 2, 0)
        # Switch surrendered suspect to passive CIVMALE & invincible so partners NEVER kill them!
        s.load_local(3); s.push_u32(0x02B8FA80); s.native("SET_PED_RELATIONSHIP_GROUP_HASH", 2, 0)
        s.load_local(3); s.push_int(0); s.native("SET_PED_CAN_BE_TARGETTED", 2, 0)
        s.load_local(3); s.push_int(1); s.native("SET_ENTITY_INVINCIBLE", 2, 0)
        s.load_local(3); s.push_int(1); s.native("SET_BLOCKING_OF_NON_TEMPORARY_EVENTS", 2, 0)
        s.load_local(3); s.push_int(1); s.native("SET_PED_KEEP_TASK", 2, 0)
        s.load_local(3); s.push_int(60000); s.native("PLAYER_PED_ID", 0, 1); s.push_int(-1); s.push_int(0)
        s.native("TASK_HANDS_UP", 5, 0)
        s.push_int(1); s.store_local(2)
        s.label(l_nxt)

    # Fallback: if no callout suspect nearby, stop closest pedestrian/criminal on the street (<20m)!
    l_sur_chk = s.new_label("sur_chk")
    s.load_local(2); s.push_int(0); s.ieq_jz(l_sur_chk)
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(1); s.native("GET_ENTITY_COORDS", 2, 3); s.store_vec3_local(6)
    s.push_int(0); s.store_local(9)
    s.load_vec3_local(6); s.push_float(20.0); s.push_int(1); s.push_int(0); s.addr_local(9); s.push_int(0); s.push_int(1); s.push_int(-1)
    s.native("GET_CLOSEST_PED", 10, 1); s.jz(l_sur_chk)
    s.load_local(9); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(l_sur_chk)
    s.load_local(9); s.native("PLAYER_PED_ID", 0, 1); s.ine(); s.jz(l_sur_chk)
    s.load_local(9); s.load_static(S_PARTNER_0); s.ine(); s.jz(l_sur_chk)
    s.load_local(9); s.load_static(S_PARTNER_1); s.ine(); s.jz(l_sur_chk)
    s.load_local(9); s.push_int(0); s.native("IS_ENTITY_DEAD", 2, 1); s.inot(); s.jz(l_sur_chk)
    s.load_local(9); s.store_static(S_STOPPED_PED)
    s.load_local(9); s.native("CLEAR_PED_TASKS_IMMEDIATELY", 1, 0)
    s.load_local(9); s.push_int(1); s.native("REMOVE_ALL_PED_WEAPONS", 2, 0)
    s.load_local(9); s.push_int(1); s.native("SET_BLOCKING_OF_NON_TEMPORARY_EVENTS", 2, 0)
    s.load_local(9); s.push_int(1); s.native("SET_PED_KEEP_TASK", 2, 0)
    s.load_local(9); s.push_int(60000); s.native("PLAYER_PED_ID", 0, 1); s.push_int(-1); s.push_int(0)
    s.native("TASK_HANDS_UP", 5, 0)
    s.push_int(1); s.store_local(2)
    s.label(l_sur_chk)

    lbl_sur_none = s.new_label("sur_none")
    s.load_local(2); s.jz(lbl_sur_none)
    # Order all PM partners & backup cops to immediately CEASE FIRE on surrendered suspects!
    for cop_st in (S_PARTNER_0, S_PARTNER_1, S_BK_PED_0, S_BK_PED_1, S_BK_PED_2, S_BK_PED_3):
        l_cf = s.new_label("cf_skip")
        s.load_static(cop_st); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(l_cf)
        s.load_static(cop_st); s.push_int(0); s.native("IS_ENTITY_DEAD", 2, 1); s.inot(); s.jz(l_cf)
        s.load_static(cop_st); s.native("CLEAR_PED_TASKS", 1, 0)
        s.label(l_cf)
    s.push_int(1); s.store_static(S_SURRENDERED)
    s.push_str("SELECT"); s.push_str("HUD_FRONTEND_DEFAULT_SOUNDSET"); s.call("__SOUND")
    emit_notify_str(s, "~b~PM:~w~ Parado! Policia! Maos para cima!")
    emit_sub_str(s, "~b~ABORDADO!~w~ Use 'Revistar Suspeito' ou 'Prender / Algemar' no botao PM!", 5500)
    s.ret(0, 0)

    s.label(lbl_sur_none)
    emit_notify_str(s, "~y~PM:~w~ Nenhum suspeito ou cidadao proximo (<20m) para abordar.")
    s.ret(0, 0)

    # =========================================================
    # __CMD_ARREST() — Prender / Algemar + Escolta real ate a Delegacia (Mission Row DP)!
    # locals: 2=target_ped, 3=ped, 4=dist, 5=veh, 6=seat
    # =========================================================
    s.func("__CMD_ARREST", params=0, num_locals=5)
    l_arr_found = s.new_label("arr_found")
    l_arr_none = s.new_label("arr_none")
    s.push_int(0); s.store_local(2)

    # 1. Check active callout suspects (<22m)
    for p_st, b_st in [(S_SUS_PED_0, S_SUS_BLIP_0), (S_SUS_PED_1, S_SUS_BLIP_1), (S_SUS_PED_2, S_SUS_BLIP_2)]:
        l_nxt = s.new_label("arr_n")
        s.load_static(p_st); s.store_local(3)
        s.load_local(3); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(l_nxt)
        s.load_local(3); s.push_int(0); s.native("IS_ENTITY_DEAD", 2, 1); s.inot(); s.jz(l_nxt)
        s.load_local(3); s.call("__DIST_TO_PLAYER"); s.store_local(4)
        s.load_local(4); s.push_float(22.0); s.flt(); s.jz(l_nxt)
        emit_remove_blip_static(b_st)
        s.load_local(3); s.store_local(2)
        s.push_int(0); s.store_static(p_st)
        s.j(l_arr_found)
        s.label(l_nxt)

    # 2. Check stopped street ped (<18m)
    s.load_static(S_STOPPED_PED); s.store_local(3)
    s.load_local(3); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(l_arr_none)
    s.load_local(3); s.push_int(0); s.native("IS_ENTITY_DEAD", 2, 1); s.inot(); s.jz(l_arr_none)
    s.load_local(3); s.call("__DIST_TO_PLAYER"); s.store_local(4)
    s.load_local(4); s.push_float(18.0); s.flt(); s.jz(l_arr_none)
    s.load_local(3); s.store_local(2)
    s.push_int(0); s.store_static(S_STOPPED_PED)

    s.label(l_arr_found)
    # Clean any previous leftover prisoner before handcuffing new one
    l_no_prev_pr = s.new_label("arr_nprev")
    s.load_static(S_PRISONER_PED); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(l_no_prev_pr)
    s.addr_static(S_PRISONER_PED); s.native("DELETE_PED", 1, 0)
    s.push_int(0); s.store_static(S_PRISONER_PED)
    s.label(l_no_prev_pr)
    emit_remove_blip_static(S_PRISONER_BLIP)
    emit_remove_blip_static(S_DP_DELIV_BLIP)

    # Handcuff & pacify prisoner so partners NEVER shoot them!
    s.load_local(2); s.store_static(S_PRISONER_PED)
    s.load_local(2); s.native("CLEAR_PED_TASKS_IMMEDIATELY", 1, 0)
    s.load_local(2); s.push_int(1); s.native("REMOVE_ALL_PED_WEAPONS", 2, 0)
    s.load_local(2); s.push_int(1); s.native("SET_ENABLE_HANDCUFFS", 2, 0)
    s.load_local(2); s.push_u32(0x02B8FA80); s.native("SET_PED_RELATIONSHIP_GROUP_HASH", 2, 0)
    s.load_local(2); s.push_int(0); s.native("SET_PED_CAN_BE_TARGETTED", 2, 0)
    s.load_local(2); s.push_int(1); s.native("SET_ENTITY_INVINCIBLE", 2, 0)
    s.load_local(2); s.push_int(1); s.native("SET_BLOCKING_OF_NON_TEMPORARY_EVENTS", 2, 0)
    s.load_local(2); s.push_int(1); s.native("SET_PED_KEEP_TASK", 2, 0)

    # Cease fire on all partners/cops
    for cop_st in (S_PARTNER_0, S_PARTNER_1, S_BK_PED_0, S_BK_PED_1, S_BK_PED_2, S_BK_PED_3):
        l_cf2 = s.new_label("cf2_skip")
        s.load_static(cop_st); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(l_cf2)
        s.load_static(cop_st); s.push_int(0); s.native("IS_ENTITY_DEAD", 2, 1); s.inot(); s.jz(l_cf2)
        s.load_static(cop_st); s.native("CLEAR_PED_TASKS", 1, 0)
        s.label(l_cf2)

    # Add prisoner blip (yellow)
    s.load_local(2); s.native("ADD_BLIP_FOR_ENTITY", 1, 1); s.store_static(S_PRISONER_BLIP)
    s.load_static(S_PRISONER_BLIP); s.push_int(5); s.native("SET_BLIP_COLOUR", 2, 0)
    s.load_static(S_PRISONER_BLIP); s.push_float(0.75); s.native("SET_BLIP_SCALE", 2, 0)

    # Add Delegacia drop-off blip with yellow GPS route (Mission Row DP front: 407.0, -984.0, 29.2)!
    s.push_float(407.0); s.push_float(-984.0); s.push_float(29.2)
    s.native("ADD_BLIP_FOR_COORD", 3, 1); s.store_static(S_DP_DELIV_BLIP)
    s.load_static(S_DP_DELIV_BLIP); s.push_int(60); s.native("SET_BLIP_SPRITE", 2, 0)
    s.load_static(S_DP_DELIV_BLIP); s.push_int(5); s.native("SET_BLIP_COLOUR", 2, 0)
    s.load_static(S_DP_DELIV_BLIP); s.push_int(1); s.native("SET_BLIP_ROUTE", 2, 0)
    s.load_static(S_DP_DELIV_BLIP); s.push_int(5); s.native("SET_BLIP_ROUTE_COLOUR", 2, 0)
    s.push_str("STRING"); s.native("BEGIN_TEXT_COMMAND_SET_BLIP_NAME", 1, 0)
    s.push_str("Entregar Preso - Delegacia PM"); s.native("ADD_TEXT_COMPONENT_SUBSTRING_PLAYER_NAME", 1, 0)
    s.load_static(S_DP_DELIV_BLIP); s.native("END_TEXT_COMMAND_SET_BLIP_NAME", 1, 0)

    # If player has a nearby vehicle, walk prisoner to back seat; else follow cuffed behind player!
    l_arr_follow = s.new_label("arr_follow")
    l_arr_done_mv = s.new_label("arr_dmv")
    s.native("GET_PLAYERS_LAST_VEHICLE", 0, 1); s.store_local(5)
    s.load_local(5); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(l_arr_follow)
    s.load_local(5); s.call("__DIST_TO_PLAYER"); s.push_float(25.0); s.flt(); s.jz(l_arr_follow)
    s.push_int(-2); s.store_local(6)
    for st_try in (2, 1, 0):
        l_asf = s.new_label(f"arr_sf_{st_try}")
        s.load_local(6); s.push_int(-2); s.ieq_jz(l_asf)
        s.load_local(5); s.push_int(st_try); s.native("IS_VEHICLE_SEAT_FREE", 2, 1); s.jz(l_asf)
        s.push_int(st_try); s.store_local(6)
        s.label(l_asf)
    s.load_local(6); s.push_int(-2); s.ine(); s.jz(l_arr_follow)
    s.load_local(2); s.load_local(5); s.push_int(15000); s.load_local(6); s.push_float(1.5); s.push_int(1); s.push_int(0)
    s.native("TASK_ENTER_VEHICLE", 7, 0)
    s.j(l_arr_done_mv)

    s.label(l_arr_follow)
    s.load_local(2); s.native("PLAYER_PED_ID", 0, 1); s.push_float(0.0); s.push_float(-1.5); s.push_float(0.0)
    s.push_float(1.5); s.push_int(-1); s.push_float(1.5); s.push_int(1)
    s.native("TASK_FOLLOW_TO_OFFSET_OF_ENTITY", 9, 0)

    s.label(l_arr_done_mv)
    s.push_int(0); s.store_static(S_SURRENDERED)
    s.push_str("SELECT"); s.push_str("HUD_FRONTEND_DEFAULT_SOUNDSET"); s.call("__SOUND")
    emit_notify_str(s, "~b~PRESO ALGEMADO!~w~ Leve o suspeito na viatura ate a Delegacia (rota amarela)!")
    emit_sub_str(s, "~y~CONDUCAO AO DP:~w~ Entre na viatura (o preso entra atras) e siga a rota amarela ate a Delegacia!", 7000)
    s.ret(0, 0)

    s.label(l_arr_none)
    emit_notify_str(s, "~y~PM:~w~ Aproxime-se (<18m) e de voz de prisao antes de algemar!")
    s.ret(0, 0)

    # =========================================================
    # __CMD_BACKUP(mode: local 0)
    # mode 0 = Viatura PMESP (police) + 2 PMs
    # mode 1 = Apoio Tatico ROTA/BAEP (police3) + 4 SWAT/Tatico
    # mode 2 = Apoio Aereo Aguia (polmav) + Pilot + Gunner
    # locals: 3=veh_hash, 4=ped_hash, 5=veh, 6=ped, 7=target, 8=wep_hash, 9..11=spawn_pos, 12=h
    # =========================================================
    s.func("__CMD_BACKUP", params=1, num_locals=10)
    s.call("__GET_FIRST_ALIVE_SUSPECT"); s.store_local(7)
    lbl_bk_end = s.new_label("bk_end")

    # Mode 2 = Helicoptero Aguia (slot 1)
    lbl_bk_ground = s.new_label("bk_ground")
    s.load_local(0); s.push_int(2); s.ieq_jz(lbl_bk_ground)

    # Clean previous air backup (slot 1)
    emit_remove_blip_static(S_BK_BLIP_1)
    emit_release_ped_static(S_BK_PED_4)
    emit_release_ped_static(S_BK_PED_5)
    emit_release_veh_static(S_BK_VEH_1)

    s.push_hash("polmav"); s.store_local(3)
    s.push_hash("s_m_y_swat_01"); s.store_local(4)
    s.load_local(3); s.call("__LOAD_MODEL"); s.jz(lbl_bk_end)
    s.load_local(4); s.call("__LOAD_MODEL"); s.jz(lbl_bk_end)

    # Spawn 45m behind & 50m above player
    s.native("PLAYER_PED_ID", 0, 1); s.push_float(0.0); s.push_float(-45.0); s.push_float(50.0)
    s.native("GET_OFFSET_FROM_ENTITY_IN_WORLD_COORDS", 4, 3); s.store_vec3_local(9)
    s.native("PLAYER_PED_ID", 0, 1); s.native("GET_ENTITY_HEADING", 1, 1); s.store_local(12)

    s.load_local(3); s.load_vec3_local(9); s.load_local(12); s.push_int(1); s.push_int(1); s.push_int(0)
    s.native("CREATE_VEHICLE", 8, 1); s.store_local(5)
    s.load_local(5); s.store_static(S_BK_VEH_1)
    s.load_local(5); s.push_int(1); s.push_int(1); s.push_int(0); s.native("SET_VEHICLE_ENGINE_ON", 4, 0)

    # Pilot (-1) & Gunner (1)
    for seat, p_st in [(-1, S_BK_PED_4), (1, S_BK_PED_5)]:
        s.load_local(5); s.push_int(6); s.load_local(4); s.push_int(seat); s.push_int(1); s.push_int(1)
        s.native("CREATE_PED_INSIDE_VEHICLE", 6, 1); s.store_local(6)
        s.load_local(6); s.store_static(p_st)
        s.load_local(6); s.push_int(1); s.native("SET_PED_AS_COP", 2, 0)
        s.load_local(6); s.load_static(S_COP_REL_GRP); s.native("SET_PED_RELATIONSHIP_GROUP_HASH", 2, 0)
        s.load_local(6); s.push_hash("WEAPON_CARBINERIFLE"); s.push_int(300); s.push_int(0); s.push_int(1)
        s.native("GIVE_WEAPON_TO_PED", 5, 0)
        s.load_local(6); s.push_int(46); s.push_int(1); s.native("SET_PED_COMBAT_ATTRIBUTES", 3, 0)

    # Heli chase target (active suspect or player!)
    lbl_h_ply = s.new_label("h_ply")
    lbl_h_go  = s.new_label("h_go")
    s.load_local(7); s.jz(lbl_h_ply)
    s.load_static(S_BK_PED_4); s.load_local(7); s.push_float(0.0); s.push_float(0.0); s.push_float(38.0)
    s.native("TASK_HELI_CHASE", 5, 0)
    s.j(lbl_h_go)
    s.label(lbl_h_ply)
    s.load_static(S_BK_PED_4); s.native("PLAYER_PED_ID", 0, 1); s.push_float(0.0); s.push_float(0.0); s.push_float(40.0)
    s.native("TASK_HELI_CHASE", 5, 0)
    s.label(lbl_h_go)

    # Blue heli blip
    s.load_local(5); s.native("ADD_BLIP_FOR_ENTITY", 1, 1); s.store_static(S_BK_BLIP_1)
    s.load_static(S_BK_BLIP_1); s.push_int(43); s.native("SET_BLIP_SPRITE", 2, 0)
    s.load_static(S_BK_BLIP_1); s.push_int(3); s.native("SET_BLIP_COLOUR", 2, 0)

    s.load_local(3); s.native("SET_MODEL_AS_NO_LONGER_NEEDED", 1, 0)
    s.load_local(4); s.native("SET_MODEL_AS_NO_LONGER_NEEDED", 1, 0)
    emit_notify_str(s, "~b~COPOM:~w~ Aguia 01 no ar! Apoio aereo em deslocamento!")
    s.ret(1, 0)

    # --- Ground Backup (mode 0 = PMESP 2 cops, mode 1 = ROTA/BAEP 4 cops) ---
    s.label(lbl_bk_ground)
    emit_remove_blip_static(S_BK_BLIP_0)
    for p_st in (S_BK_PED_0, S_BK_PED_1, S_BK_PED_2, S_BK_PED_3):
        emit_release_ped_static(p_st)
    emit_release_veh_static(S_BK_VEH_0)

    lbl_bk_tac = s.new_label("bk_tac")
    lbl_bk_go  = s.new_label("bk_go")
    s.load_local(0); s.push_int(1); s.ieq_jz(lbl_bk_tac)
    s.push_hash("police3"); s.store_local(3)
    s.push_hash("s_m_y_swat_01"); s.store_local(4)
    s.push_hash("WEAPON_CARBINERIFLE"); s.store_local(8)
    s.j(lbl_bk_go)
    s.label(lbl_bk_tac)
    s.push_hash("police"); s.store_local(3)
    s.push_hash("s_m_y_cop_01"); s.store_local(4)
    s.push_hash("WEAPON_COMBATPISTOL"); s.store_local(8)
    s.label(lbl_bk_go)

    s.load_local(3); s.call("__LOAD_MODEL"); s.jz(lbl_bk_end)
    s.load_local(4); s.call("__LOAD_MODEL"); s.jz(lbl_bk_end)

    # Find road node ~55m behind player
    s.native("PLAYER_PED_ID", 0, 1); s.push_float(0.0); s.push_float(-55.0); s.push_float(0.0)
    s.native("GET_OFFSET_FROM_ENTITY_IN_WORLD_COORDS", 4, 3); s.store_vec3_local(9)
    s.load_vec3_local(9); s.addr_local(9); s.addr_local(12); s.push_int(1); s.push_float(3.0); s.push_int(0)
    s.native("GET_CLOSEST_VEHICLE_NODE_WITH_HEADING", 8, 1); s.drop()

    s.load_local(3); s.load_vec3_local(9); s.load_local(12); s.push_int(1); s.push_int(1); s.push_int(0)
    s.native("CREATE_VEHICLE", 8, 1); s.store_local(5)
    s.load_local(5); s.store_static(S_BK_VEH_0)
    s.load_local(5); s.push_float(5.0); s.native("SET_VEHICLE_ON_GROUND_PROPERLY", 2, 1); s.drop()
    s.load_local(5); s.push_int(1); s.push_int(1); s.push_int(0); s.native("SET_VEHICLE_ENGINE_ON", 4, 0)
    s.load_local(5); s.push_int(1); s.native("SET_VEHICLE_SIREN", 2, 0)

    # Spawn 2 cops (seats -1, 0), and if mode==1 spawn 2 more (seats 1, 2)
    def emit_spawn_cop(seat, p_st):
        s.load_local(5); s.push_int(6); s.load_local(4); s.push_int(seat); s.push_int(1); s.push_int(1)
        s.native("CREATE_PED_INSIDE_VEHICLE", 6, 1); s.store_local(6)
        s.load_local(6); s.store_static(p_st)
        s.load_local(6); s.push_int(1); s.native("SET_PED_AS_COP", 2, 0)
        s.load_local(6); s.load_static(S_COP_REL_GRP); s.native("SET_PED_RELATIONSHIP_GROUP_HASH", 2, 0)
        s.load_local(6); s.load_local(8); s.push_int(250); s.push_int(0); s.push_int(1)
        s.native("GIVE_WEAPON_TO_PED", 5, 0)
        s.load_local(6); s.push_int(100); s.native("SET_PED_ARMOUR", 2, 0)
        s.load_local(6); s.push_int(70); s.native("SET_PED_ACCURACY", 2, 0)
        s.load_local(6); s.push_int(46); s.push_int(1); s.native("SET_PED_COMBAT_ATTRIBUTES", 3, 0)
        s.load_local(6); s.push_int(1); s.native("SET_PED_KEEP_TASK", 2, 0)

    emit_spawn_cop(-1, S_BK_PED_0)
    emit_spawn_cop( 0, S_BK_PED_1)
    lbl_only2 = s.new_label("only2")
    s.load_local(0); s.push_int(1); s.ieq_jz(lbl_only2)
    emit_spawn_cop(1, S_BK_PED_2)
    emit_spawn_cop(2, S_BK_PED_3)
    s.label(lbl_only2)

    # Driver chases active suspect if alive, else escorts player
    lbl_g_ply = s.new_label("g_ply")
    lbl_g_ok  = s.new_label("g_ok")
    s.load_local(7); s.jz(lbl_g_ply)
    s.load_static(S_BK_PED_0); s.load_local(7); s.native("TASK_VEHICLE_CHASE", 2, 0)
    s.j(lbl_g_ok)
    s.label(lbl_g_ply)
    s.load_static(S_BK_PED_0); s.native("PLAYER_PED_ID", 0, 1); s.native("TASK_VEHICLE_CHASE", 2, 0)
    s.label(lbl_g_ok)

    # Blue cruiser blip
    s.load_local(5); s.native("ADD_BLIP_FOR_ENTITY", 1, 1); s.store_static(S_BK_BLIP_0)
    s.load_static(S_BK_BLIP_0); s.push_int(56); s.native("SET_BLIP_SPRITE", 2, 0)
    s.load_static(S_BK_BLIP_0); s.push_int(3); s.native("SET_BLIP_COLOUR", 2, 0)

    s.load_local(3); s.native("SET_MODEL_AS_NO_LONGER_NEEDED", 1, 0)
    s.load_local(4); s.native("SET_MODEL_AS_NO_LONGER_NEEDED", 1, 0)

    lbl_msg_pm = s.new_label("msg_pm")
    s.load_local(0); s.push_int(1); s.ieq_jz(lbl_msg_pm)
    emit_notify_str(s, "~b~COPOM:~w~ Equipe Tatica ROTA/BAEP (4 PMs) despachada!")
    s.j(lbl_bk_end)
    s.label(lbl_msg_pm)
    emit_notify_str(s, "~b~COPOM:~w~ Viatura PMESP de reforco a caminho!")

    s.label(lbl_bk_end)
    s.ret(1, 0)

    # =========================================================
    # __HANDLE_CMD(k: local 0)
    # 1 = Toggle Auto-Patrol
    # 2 = Callout 1 (Perseguicao Carro)
    # 3 = Callout 2 (Fuga Moto ROCAM)
    # 4 = Callout 3 (Assalto Armado)
    # 5 = Callout 4 (Tiroteio Gangue)
    # 6 = Callout 5 (Motorista Perigoso)
    # 7 = Cancel Callout
    # 8 = Dar Voz de Prisao (Render)
    # 9 = Prender Suspeito
    # 10 = Reforco PM (Viatura + 2)
    # 11 = Apoio Tatico ROTA/BAEP (4)
    # 12 = Apoio Aereo Aguia (Heli)
    # 13 = SAMU / Curar e Limpar Area
    # 14 = Dispensar Reforcos
    # 15 = Sair de Servico (Clean Shutdown!)
    # =========================================================
    s.func("__HANDLE_CMD", params=1, num_locals=0)
    cmd_lbls = {k: s.new_label(f"cmd{k}") for k in range(1, 18)}
    l_end = s.new_label("cmd_end")
    s.load_local(0)
    s.switch([(k, cmd_lbls[k]) for k in range(1, 18)])
    s.j(l_end)

    # 1: Toggle Auto-Patrol
    s.label(cmd_lbls[1])
    s.load_static(S_AUTO_PATROL); s.inot(); s.store_static(S_AUTO_PATROL)
    l_ap_off = s.new_label("ap_off")
    s.load_static(S_AUTO_PATROL); s.jz(l_ap_off)
    s.native("GET_GAME_TIMER", 0, 1); s.push_int(20000); s.iadd(); s.store_static(S_NEXT_AUTO_TIME)
    emit_notify_str(s, "~b~COPOM:~w~ Patrulha automatica ATIVADA (chamados a cada 45s).")
    s.j(l_end)
    s.label(l_ap_off)
    emit_notify_str(s, "~y~COPOM:~w~ Patrulha automatica DESATIVADA (modo manual).")
    s.j(l_end)

    # 2..6: Dispatch Callouts 1..5
    for k, ctype in [(2, 1), (3, 2), (4, 3), (5, 4), (6, 5)]:
        s.label(cmd_lbls[k])
        s.push_int(ctype); s.call("__START_CALLOUT")
        s.j(l_end)

    # 7: Cancel Callout
    s.label(cmd_lbls[7])
    s.call("__CLEANUP_CALLOUT")
    s.native("GET_GAME_TIMER", 0, 1); s.push_int(45000); s.iadd(); s.store_static(S_NEXT_AUTO_TIME)
    emit_notify_str(s, "~y~COPOM:~w~ Ocorrencia atual cancelada.")
    s.j(l_end)

    # 8: Surrender
    s.label(cmd_lbls[8])
    s.call("__CMD_SURRENDER")
    s.j(l_end)

    # 9: Arrest
    s.label(cmd_lbls[9])
    s.call("__CMD_ARREST")
    s.j(l_end)

    # 10, 11, 12: Backup
    for k, mode in [(10, 0), (11, 1), (12, 2)]:
        s.label(cmd_lbls[k])
        s.push_int(mode); s.call("__CMD_BACKUP")
        s.j(l_end)

    # 13: SAMU / Heal & Clean
    s.label(cmd_lbls[13])
    s.call("__EQUIP_POLICE_KIT")
    emit_notify_str(s, "~g~SAMU:~w~ Vida, colete e municao restaurados!")
    s.j(l_end)

    # 14: Dismiss Backup
    s.label(cmd_lbls[14])
    s.call("__CLEANUP_BACKUP")
    emit_notify_str(s, "~b~COPOM:~w~ Todas as unidades de reforco dispensadas.")
    s.j(l_end)

    # 15: Go Off-Duty (Clean Shutdown!)
    s.label(cmd_lbls[15])
    s.call("__CLEANUP_CALLOUT")
    s.call("__CLEANUP_BACKUP")
    emit_remove_blip_static(S_PRISONER_BLIP)
    emit_remove_blip_static(S_DP_DELIV_BLIP)
    emit_release_ped_static(S_PRISONER_PED)
    s.push_int(0); s.store_static(S_ON_DUTY)
    s.push_int(0); s.store_static(S_MENU_OPEN)
    s.push_int(5); s.native("SET_MAX_WANTED_LEVEL", 1, 0)
    s.native("PLAYER_ID", 0, 1); s.push_int(0); s.native("SET_POLICE_IGNORE_PLAYER", 2, 0)
    emit_notify_str(s, "~y~COPOM PM:~w~ Voce saiu de servico. Va ate a Delegacia (E) para retornar!")
    s.j(l_end)

    # 16: Chamar Parceiro PM (entra na viatura do jogador e ajuda no combate!)
    s.label(cmd_lbls[16])
    s.call("__CMD_PARTNER")
    s.j(l_end)

    # 17: Revistar Suspeito / Pedestre (Busca Pessoal StopThePed!)
    s.label(cmd_lbls[17])
    s.call("__CMD_SEARCH")

    s.label(l_end)
    s.ret(1, 0)

    # =========================================================
    # __DP_DRAW_TEXT(txt:0, x:1, y:2, scale:3, font:4, centre:5, r:6, g:7, b:8)
    # =========================================================
    s.func("__DP_DRAW_TEXT", params=9, num_locals=0)
    s.load_local(4); s.native("SET_TEXT_FONT", 1, 0)
    s.load_local(3); s.load_local(3); s.native("SET_TEXT_SCALE", 2, 0)
    s.load_local(6); s.load_local(7); s.load_local(8); s.push_int(255)
    s.native("SET_TEXT_COLOUR", 4, 0)
    s.load_local(5); s.native("SET_TEXT_CENTRE", 1, 0)
    s.push_float(0.03); s.push_float(0.285); s.native("SET_TEXT_WRAP", 2, 0)
    s.push_str("STRING"); s.native("BEGIN_TEXT_COMMAND_DISPLAY_TEXT", 1, 0)
    s.load_local(0); s.native("ADD_TEXT_COMPONENT_SUBSTRING_PLAYER_NAME", 1, 0)
    s.load_local(1); s.load_local(2); s.push_int(0)
    s.native("END_TEXT_COMMAND_DISPLAY_TEXT", 3, 0)
    s.ret(9, 0)

    # =========================================================
    # __DP_DRAW_ROW(idx:0, txt:1) -> draws 1 LSPDFR menu row (selected = white bg / black txt)
    # locals: 4 = y_center
    # =========================================================
    s.func("__DP_DRAW_ROW", params=2, num_locals=1)
    # y = 0.168 + idx * 0.034
    s.load_local(0); s.i2f(); s.push_float(0.034); s.fmul()
    s.push_float(0.168); s.fadd(); s.store_local(4)
    lbl_not_sel = s.new_label("dpr_ns")
    lbl_row_end = s.new_label("dpr_end")
    s.load_local(0); s.load_static(S_MENU_SEL); s.ieq_jz(lbl_not_sel)
    # Selected row: white rectangle + black text
    s.push_float(0.155); s.load_local(4); s.push_float(0.25); s.push_float(0.034)
    s.push_int(245); s.push_int(245); s.push_int(245); s.push_int(245); s.push_int(0)
    s.native("DRAW_RECT", 9, 0)
    s.load_local(1); s.push_float(0.038); s.load_local(4); s.push_float(0.013); s.fsub()
    s.push_float(0.35); s.push_int(0); s.push_int(0)
    s.push_int(10); s.push_int(10); s.push_int(10)
    s.call("__DP_DRAW_TEXT")
    s.j(lbl_row_end)
    s.label(lbl_not_sel)
    # Normal row: translucent black rectangle + white text
    s.push_float(0.155); s.load_local(4); s.push_float(0.25); s.push_float(0.034)
    s.push_int(10); s.push_int(10); s.push_int(10); s.push_int(205); s.push_int(0)
    s.native("DRAW_RECT", 9, 0)
    s.load_local(1); s.push_float(0.038); s.load_local(4); s.push_float(0.013); s.fsub()
    s.push_float(0.35); s.push_int(0); s.push_int(0)
    s.push_int(245); s.push_int(245); s.push_int(245)
    s.call("__DP_DRAW_TEXT")
    s.label(lbl_row_end)
    s.ret(2, 0)

    # =========================================================
    # __DP_EQUIP_EUP(preset_idx: local 0) -> applies real EUP uniform from Police Locker
    # locals: 3 = ped
    # =========================================================
    s.func("__DP_EQUIP_EUP", params=1, num_locals=1)
    lbl_dpe_fail = s.new_label("dpe_fail")
    s.push_hash("mp_m_freemode_01"); s.call("__LOAD_MODEL"); s.jz(lbl_dpe_fail)
    s.native("PLAYER_ID", 0, 1); s.push_hash("mp_m_freemode_01"); s.native("SET_PLAYER_MODEL", 2, 0)
    s.push_int(0); s.native("WAIT", 1, 0)
    s.push_hash("mp_m_freemode_01"); s.native("SET_MODEL_AS_NO_LONGER_NEEDED", 1, 0)
    s.native("PLAYER_PED_ID", 0, 1); s.store_local(3)
    s.load_local(3); s.native("SET_PED_DEFAULT_COMPONENT_VARIATION", 1, 0)
    s.load_local(3); s.push_int(0); s.push_int(0); s.push_int(0); s.push_int(0)
    s.native("SET_PED_COMPONENT_VARIATION", 5, 0)
    s.load_local(3); s.push_int(2); s.push_int(2); s.push_int(0); s.push_int(0)
    s.native("SET_PED_COMPONENT_VARIATION", 5, 0)
    s.load_local(3); s.push_int(0); s.native("CLEAR_PED_PROP", 2, 0)
    s.load_local(3); s.push_int(1); s.native("CLEAR_PED_PROP", 2, 0)
    dpe_lbls = [s.new_label(f"dpe_{i}") for i in range(len(DP_EUP_PRESETS))]
    dpe_done = s.new_label("dpe_done")
    s.load_local(0); s.switch([(i, dpe_lbls[i]) for i in range(len(DP_EUP_PRESETS))])
    s.j(dpe_lbls[0])
    for i, (lbl, comps, props) in enumerate(DP_EUP_PRESETS):
        s.label(dpe_lbls[i])
        for cid, drw, tex in comps:
            s.load_local(3); s.push_int(cid); s.push_int(drw); s.push_int(tex); s.push_int(0)
            s.native("SET_PED_COMPONENT_VARIATION", 5, 0)
        for pid, drw, tex in props:
            s.load_local(3); s.push_int(pid); s.push_int(drw); s.push_int(tex); s.push_int(1)
            s.native("SET_PED_PROP_INDEX", 5, 0)
        emit_notify_str(s, f"~b~Vestiario DP:~w~ {lbl} equipada!")
        s.j(dpe_done)
    s.label(dpe_done)
    s.call("__EQUIP_POLICE_KIT")
    s.ret(1, 0)
    s.label(lbl_dpe_fail)
    s.push_hash("s_m_y_cop_01"); s.call("__LOAD_MODEL"); s.drop()
    s.native("PLAYER_ID", 0, 1); s.push_hash("s_m_y_cop_01"); s.native("SET_PLAYER_MODEL", 2, 0)
    s.push_int(0); s.native("WAIT", 1, 0)
    s.call("__EQUIP_POLICE_KIT")
    s.ret(1, 0)

    # =========================================================
    # __DP_SPAWN_GARAGE_VEH(veh_idx: local 0) -> spawns chosen police vehicle safely outside DP
    # locals: 3 = hash, 4..6 = pos, 7 = veh
    # =========================================================
    s.func("__DP_SPAWN_GARAGE_VEH", params=1, num_locals=5)
    lbl_gv_end = s.new_label("gv_end")
    gv_lbls = [s.new_label(f"gv_{i}") for i in range(len(DP_GARAGE_VEHS))]
    gv_go = s.new_label("gv_go")
    s.load_local(0); s.switch([(i, gv_lbls[i]) for i in range(len(DP_GARAGE_VEHS))])
    s.j(gv_lbls[0])
    for i, (vname, vmodel) in enumerate(DP_GARAGE_VEHS):
        s.label(gv_lbls[i])
        s.push_hash(vmodel); s.store_local(3)
        s.j(gv_go)
    s.label(gv_go)
    s.load_local(3); s.call("__LOAD_MODEL"); s.jz(lbl_gv_end)
    # Spawn cleanly at Mission Row front curb (408.0, -980.0, 29.3) if near DP, else 6m ahead
    s.native("PLAYER_PED_ID", 0, 1); s.push_float(0.0); s.push_float(6.0); s.push_float(0.5)
    s.native("GET_OFFSET_FROM_ENTITY_IN_WORLD_COORDS", 4, 3); s.store_vec3_local(4)
    s.load_local(3); s.load_vec3_local(4)
    s.native("PLAYER_PED_ID", 0, 1); s.native("GET_ENTITY_HEADING", 1, 1)
    s.push_int(1); s.push_int(1); s.push_int(0)
    s.native("CREATE_VEHICLE", 8, 1); s.store_local(7)
    lbl_gv_rel = s.new_label("gv_rel")
    s.load_local(7); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(lbl_gv_rel)
    s.load_local(7); s.push_float(5.0); s.native("SET_VEHICLE_ON_GROUND_PROPERLY", 2, 1); s.drop()
    s.load_local(7); s.push_float(0.0); s.native("SET_VEHICLE_DIRT_LEVEL", 2, 0)
    s.load_local(7); s.push_int(1); s.push_int(1); s.push_int(0); s.native("SET_VEHICLE_ENGINE_ON", 4, 0)
    emit_notify_str(s, "~g~Garagem DP:~w~ Viatura liberada na sua frente!")
    s.addr_local(7); s.native("SET_VEHICLE_AS_NO_LONGER_NEEDED", 1, 0)
    s.label(lbl_gv_rel)
    s.load_local(3); s.native("SET_MODEL_AS_NO_LONGER_NEEDED", 1, 0)
    s.label(lbl_gv_end)
    s.ret(1, 0)

    # =========================================================
    # __TICK_STATION_MENU() -> Mission Row DP marker + native LSPDFR 0.4 menu
    # locals: 2..4 = player pos, 5 = dist1, 6 = dist2, 7 = max_items, 8 = now, 9 = footer_y
    # =========================================================
    s.func("__TICK_STATION_MENU", params=0, num_locals=8)
    lbl_sm_end = s.new_label("sm_end")
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(1)
    s.native("GET_ENTITY_COORDS", 2, 3); s.store_vec3_local(2)

    # Distances to DP Central entrance (428.0, -981.0, 30.7) and inside lobby/locker (441.2, -981.9, 30.7)
    s.load_vec3_local(2); s.push_float(428.0); s.push_float(-981.0); s.push_float(30.7)
    s.native("VDIST", 6, 1); s.store_local(5)
    s.load_vec3_local(2); s.push_float(441.2); s.push_float(-981.9); s.push_float(30.7)
    s.native("VDIST", 6, 1); s.store_local(6)

    # Draw bright blue cylinder markers when within 50m
    for dloc, mx, my, mz in [(5, 428.0, -981.0, 29.7), (6, 441.2, -981.9, 29.7)]:
        l_nom = s.new_label("dp_nom")
        s.load_local(dloc); s.push_float(50.0); s.flt(); s.jz(l_nom)
        s.push_int(1)
        s.push_float(mx); s.push_float(my); s.push_float(mz)
        s.push_float(0.0); s.push_float(0.0); s.push_float(0.0)
        s.push_float(0.0); s.push_float(0.0); s.push_float(0.0)
        s.push_float(1.6); s.push_float(1.6); s.push_float(0.9)
        s.push_int(36); s.push_int(120); s.push_int(235); s.push_int(175)
        s.push_int(0); s.push_int(0); s.push_int(2); s.push_int(0)
        s.push_int(0); s.push_int(0); s.push_int(0)
        s.native("DRAW_MARKER", 24, 0)
        s.label(l_nom)

    # Check if menu is currently open
    lbl_is_open = s.new_label("sm_is_open")
    s.load_static(S_MENU_OPEN); s.push_int(0); s.ieq_jz(lbl_is_open)

    # Menu closed: check if player is within 3.8m of either marker
    s.load_local(5); s.push_float(3.8); s.flt()
    s.load_local(6); s.push_float(3.8); s.flt(); s.ior()
    s.jz(lbl_sm_end)
    s.push_str("STRING"); s.native("BEGIN_TEXT_COMMAND_DISPLAY_HELP", 1, 0)
    s.push_str("Pressione ~INPUT_CONTEXT~ (E) para abrir o Menu da Delegacia (LSPDFR BR)")
    s.native("ADD_TEXT_COMPONENT_SUBSTRING_PLAYER_NAME", 1, 0)
    s.push_int(0); s.push_int(0); s.push_int(1); s.push_int(-1)
    s.native("END_TEXT_COMMAND_DISPLAY_HELP", 4, 0)
    # Open menu on E (51)
    s.push_int(0); s.push_int(51); s.native("IS_DISABLED_CONTROL_JUST_PRESSED", 2, 1)
    s.jz(lbl_sm_end)
    s.push_int(1); s.store_static(S_MENU_OPEN)
    s.push_int(0); s.store_static(S_MENU_PAGE)
    s.push_int(0); s.store_static(S_MENU_SEL)
    s.native("GET_GAME_TIMER", 0, 1); s.store_static(S_MENU_NAV_T)
    s.push_str("SELECT"); s.push_str("HUD_FRONTEND_DEFAULT_SOUNDSET"); s.call("__SOUND")
    s.j(lbl_sm_end)

    # --- MENU OPEN: disable movement/combat controls, draw LSPDFR 0.4 box, handle nav ---
    s.label(lbl_is_open)
    for c_dis in (24, 25, 30, 31, 32, 33, 34, 35, 37, 44, 45, 51, 140, 141, 142, 172, 173, 176, 177):
        s.push_int(0); s.push_int(c_dis); s.push_int(1)
        s.native("DISABLE_CONTROL_ACTION", 3, 0)

    # 1. Blue LSPDFR 0.4 Banner (x=0.155, y=0.088, w=0.25, h=0.088)
    s.push_float(0.155); s.push_float(0.088); s.push_float(0.25); s.push_float(0.088)
    s.push_int(36); s.push_int(115); s.push_int(205); s.push_int(240); s.push_int(0)
    s.native("DRAW_RECT", 9, 0)
    s.push_str("LSPDFR BR 0.4"); s.push_float(0.155); s.push_float(0.056)
    s.push_float(0.92); s.push_int(1); s.push_int(1)
    s.push_int(255); s.push_int(255); s.push_int(255)
    s.call("__DP_DRAW_TEXT")

    # 2. Black Subtitle Bar (y=0.146, h=0.030)
    s.push_float(0.155); s.push_float(0.146); s.push_float(0.25); s.push_float(0.030)
    s.push_int(0); s.push_int(0); s.push_int(0); s.push_int(240); s.push_int(0)
    s.native("DRAW_RECT", 9, 0)

    # Draw Page-specific subtitle + rows + compute max_items (local 7)
    p_lbls = [s.new_label("dpp_0"), s.new_label("dpp_1"), s.new_label("dpp_2")]
    p_after_draw = s.new_label("dpp_after")
    s.load_static(S_MENU_PAGE); s.switch([(0, p_lbls[0]), (1, p_lbls[1]), (2, p_lbls[2])])
    s.j(p_lbls[0])

    # PAGE 0: Main Station Menu (Off-Duty vs On-Duty)
    s.label(p_lbls[0])
    s.push_str("DELEGACIA POLICIA MILITAR"); s.push_float(0.038); s.push_float(0.135)
    s.push_float(0.32); s.push_int(0); s.push_int(0)
    s.push_int(255); s.push_int(255); s.push_int(255)
    s.call("__DP_DRAW_TEXT")
    lbl_p0_on = s.new_label("p0_on")
    s.load_static(S_ON_DUTY); s.push_int(0); s.ieq_jz(lbl_p0_on)
    # Off-Duty (1 item - exact match to Print 1!)
    s.push_int(0); s.push_str("Entrar em Servico"); s.call("__DP_DRAW_ROW")
    s.push_int(1); s.store_local(7)
    s.j(p_after_draw)
    s.label(lbl_p0_on)
    # On-Duty (4 items - exact match to Print 2!)
    for idx, txt in [
        (0, "Vestiario Policial"),
        (1, "Garagem Policial"),
        (2, "Iniciar Ocorrencia COPOM"),
        (3, "Sair de Servico"),
    ]:
        s.push_int(idx); s.push_str(txt); s.call("__DP_DRAW_ROW")
    s.push_int(4); s.store_local(7)
    s.j(p_after_draw)

    # PAGE 1: Vestiario Policial (8 items)
    s.label(p_lbls[1])
    s.push_str("VESTIARIO POLICIAL (FARDAS BR)"); s.push_float(0.038); s.push_float(0.135)
    s.push_float(0.32); s.push_int(0); s.push_int(0)
    s.push_int(255); s.push_int(255); s.push_int(255)
    s.call("__DP_DRAW_TEXT")
    for idx, (lbl, _, _) in enumerate(DP_EUP_PRESETS):
        s.push_int(idx); s.push_str(lbl); s.call("__DP_DRAW_ROW")
    s.push_int(6); s.push_str("Policial PM Classico"); s.call("__DP_DRAW_ROW")
    s.push_int(7); s.push_str("Equipar Armamento + Colete"); s.call("__DP_DRAW_ROW")
    s.push_int(8); s.store_local(7)
    s.j(p_after_draw)

    # PAGE 2: Garagem Policial (9 items)
    s.label(p_lbls[2])
    s.push_str("GARAGEM DE VIATURAS BR"); s.push_float(0.038); s.push_float(0.135)
    s.push_float(0.32); s.push_int(0); s.push_int(0)
    s.push_int(255); s.push_int(255); s.push_int(255)
    s.call("__DP_DRAW_TEXT")
    for idx, (vname, _) in enumerate(DP_GARAGE_VEHS):
        s.push_int(idx); s.push_str(vname); s.call("__DP_DRAW_ROW")
    s.push_int(len(DP_GARAGE_VEHS)); s.store_local(7)

    # 3. Footer Description Bar
    s.label(p_after_draw)
    # footer_y = 0.168 + max_items * 0.034 + 0.010
    s.load_local(7); s.i2f(); s.push_float(0.034); s.fmul()
    s.push_float(0.178); s.fadd(); s.store_local(9)
    s.push_float(0.155); s.load_local(9); s.push_float(0.25); s.push_float(0.048)
    s.push_int(0); s.push_int(0); s.push_int(0); s.push_int(225); s.push_int(0)
    s.native("DRAW_RECT", 9, 0)
    s.push_str("W/S ou Setas: Mover  |  E: Confirmar  |  X: Voltar")
    s.push_float(0.038); s.load_local(9); s.push_float(0.014); s.fsub()
    s.push_float(0.27); s.push_int(0); s.push_int(0)
    s.push_int(215); s.push_int(215); s.push_int(215)
    s.call("__DP_DRAW_TEXT")

    # 4. Navigation Input (Up: 172 or 32, Down: 173 or 33, with 180ms debounce)
    s.native("GET_GAME_TIMER", 0, 1); s.store_local(8)
    lbl_no_nav = s.new_label("dp_nonav")
    s.load_local(8); s.load_static(S_MENU_NAV_T); s.isub(); s.push_int(170); s.ige_jz(lbl_no_nav)
    # UP?
    lbl_chk_dn = s.new_label("dp_chkdn")
    s.push_int(0); s.push_int(172); s.native("IS_DISABLED_CONTROL_JUST_PRESSED", 2, 1)
    s.push_int(0); s.push_int(32); s.native("IS_DISABLED_CONTROL_JUST_PRESSED", 2, 1); s.ior()
    s.jz(lbl_chk_dn)
    s.load_static(S_MENU_SEL); s.push_int(1); s.isub(); s.store_static(S_MENU_SEL)
    l_wrap_hi = s.new_label("dp_whi")
    s.load_static(S_MENU_SEL); s.push_int(0); s.ilt_jz(l_wrap_hi)
    s.load_local(7); s.push_int(1); s.isub(); s.store_static(S_MENU_SEL)
    s.label(l_wrap_hi)
    s.load_local(8); s.store_static(S_MENU_NAV_T)
    s.push_str("NAV_UP_DOWN"); s.push_str("HUD_FRONTEND_DEFAULT_SOUNDSET"); s.call("__SOUND")
    s.j(lbl_no_nav)
    # DOWN?
    s.label(lbl_chk_dn)
    s.push_int(0); s.push_int(173); s.native("IS_DISABLED_CONTROL_JUST_PRESSED", 2, 1)
    s.push_int(0); s.push_int(33); s.native("IS_DISABLED_CONTROL_JUST_PRESSED", 2, 1); s.ior()
    s.jz(lbl_no_nav)
    s.load_static(S_MENU_SEL); s.push_int(1); s.iadd(); s.store_static(S_MENU_SEL)
    l_wrap_lo = s.new_label("dp_wlo")
    s.load_static(S_MENU_SEL); s.load_local(7); s.ige_jz(l_wrap_lo)
    s.push_int(0); s.store_static(S_MENU_SEL)
    s.label(l_wrap_lo)
    s.load_local(8); s.store_static(S_MENU_NAV_T)
    s.push_str("NAV_UP_DOWN"); s.push_str("HUD_FRONTEND_DEFAULT_SOUNDSET"); s.call("__SOUND")
    s.label(lbl_no_nav)

    # 5. BACK / CLOSE Input (177 = Cancel/X or 194 = Backspace/B)
    lbl_no_back = s.new_label("dp_noback")
    s.push_int(0); s.push_int(177); s.native("IS_DISABLED_CONTROL_JUST_PRESSED", 2, 1)
    s.push_int(0); s.push_int(194); s.native("IS_DISABLED_CONTROL_JUST_PRESSED", 2, 1); s.ior()
    s.jz(lbl_no_back)
    s.push_str("BACK"); s.push_str("HUD_FRONTEND_DEFAULT_SOUNDSET"); s.call("__SOUND")
    l_close_it = s.new_label("dp_close")
    s.load_static(S_MENU_PAGE); s.push_int(0); s.igt_jz(l_close_it)
    s.push_int(0); s.store_static(S_MENU_PAGE)
    s.push_int(0); s.store_static(S_MENU_SEL)
    s.j(lbl_sm_end)
    s.label(l_close_it)
    s.push_int(0); s.store_static(S_MENU_OPEN)
    s.j(lbl_sm_end)
    s.label(lbl_no_back)

    # 6. CONFIRM Input (51 = E or 176 = Accept/A)
    s.push_int(0); s.push_int(51); s.native("IS_DISABLED_CONTROL_JUST_PRESSED", 2, 1)
    s.push_int(0); s.push_int(176); s.native("IS_DISABLED_CONTROL_JUST_PRESSED", 2, 1); s.ior()
    s.jz(lbl_sm_end)
    s.push_str("SELECT"); s.push_str("HUD_FRONTEND_DEFAULT_SOUNDSET"); s.call("__SOUND")

    # Dispatch selection by page
    ap_lbls = [s.new_label("dpa_0"), s.new_label("dpa_1"), s.new_label("dpa_2")]
    s.load_static(S_MENU_PAGE); s.switch([(0, ap_lbls[0]), (1, ap_lbls[1]), (2, ap_lbls[2])])
    s.j(lbl_sm_end)

    # Action Page 0
    s.label(ap_lbls[0])
    l_a0_on = s.new_label("dpa0_on")
    s.load_static(S_ON_DUTY); s.push_int(0); s.ieq_jz(l_a0_on)
    # Off-Duty -> Go On Duty!
    s.push_int(1); s.store_static(S_ON_DUTY)
    s.push_int(0); s.native("SET_MAX_WANTED_LEVEL", 1, 0)
    s.native("PLAYER_ID", 0, 1); s.native("CLEAR_PLAYER_WANTED_LEVEL", 1, 0)
    s.native("PLAYER_ID", 0, 1); s.push_int(1); s.native("SET_POLICE_IGNORE_PLAYER", 2, 0)
    s.push_int(0); s.call("__DP_EQUIP_EUP")
    s.push_int(0); s.store_static(S_MENU_SEL)
    emit_notify_str(s, "~b~DELEGACIA PMESP:~w~ Voce entrou em servico! Acesse Vestiario ou Garagem.")
    s.j(lbl_sm_end)

    s.label(l_a0_on)
    a0_i = [s.new_label(f"dpa0_i{k}") for k in range(4)]
    s.load_static(S_MENU_SEL); s.switch([(k, a0_i[k]) for k in range(4)])
    s.j(lbl_sm_end)
    # 0 -> Open Vestiario
    s.label(a0_i[0])
    s.push_int(1); s.store_static(S_MENU_PAGE); s.push_int(0); s.store_static(S_MENU_SEL)
    s.j(lbl_sm_end)
    # 1 -> Open Garagem
    s.label(a0_i[1])
    s.push_int(2); s.store_static(S_MENU_PAGE); s.push_int(0); s.store_static(S_MENU_SEL)
    s.j(lbl_sm_end)
    # 2 -> Start Random Callout
    s.label(a0_i[2])
    s.push_int(0); s.store_static(S_MENU_OPEN)
    s.push_int(1); s.push_int(6); s.native("GET_RANDOM_INT_IN_RANGE", 2, 1)
    s.call("__START_CALLOUT")
    s.j(lbl_sm_end)
    # 3 -> Go Off Duty
    s.label(a0_i[3])
    s.push_int(15); s.call("__HANDLE_CMD")
    s.push_hash("player_zero"); s.call("__LOAD_MODEL"); s.drop()
    s.native("PLAYER_ID", 0, 1); s.push_hash("player_zero"); s.native("SET_PLAYER_MODEL", 2, 0)
    s.push_int(0); s.native("WAIT", 1, 0)
    s.push_hash("player_zero"); s.native("SET_MODEL_AS_NO_LONGER_NEEDED", 1, 0)
    s.push_int(0); s.store_static(S_MENU_SEL)
    s.j(lbl_sm_end)

    # Action Page 1 (Vestiario)
    s.label(ap_lbls[1])
    l_p1_kit = s.new_label("dpa1_kit")
    l_p1_cop = s.new_label("dpa1_cop")
    s.load_static(S_MENU_SEL); s.push_int(7); s.ieq_jz(l_p1_kit)
    s.call("__EQUIP_POLICE_KIT")
    emit_notify_str(s, "~b~Vestiario DP:~w~ Armamento PM + Colete equipados!")
    s.j(lbl_sm_end)
    s.label(l_p1_kit)
    s.load_static(S_MENU_SEL); s.push_int(6); s.ieq_jz(l_p1_cop)
    s.push_hash("s_m_y_cop_01"); s.call("__LOAD_MODEL"); s.drop()
    s.native("PLAYER_ID", 0, 1); s.push_hash("s_m_y_cop_01"); s.native("SET_PLAYER_MODEL", 2, 0)
    s.push_int(0); s.native("WAIT", 1, 0)
    s.native("PLAYER_PED_ID", 0, 1); s.native("SET_PED_DEFAULT_COMPONENT_VARIATION", 1, 0)
    s.push_hash("s_m_y_cop_01"); s.native("SET_MODEL_AS_NO_LONGER_NEEDED", 1, 0)
    s.call("__EQUIP_POLICE_KIT")
    emit_notify_str(s, "~b~Vestiario DP:~w~ Policial PM Classico equipado!")
    s.j(lbl_sm_end)
    s.label(l_p1_cop)
    s.load_static(S_MENU_SEL); s.call("__DP_EQUIP_EUP")
    s.j(lbl_sm_end)

    # Action Page 2 (Garagem)
    s.label(ap_lbls[2])
    s.push_int(0); s.store_static(S_MENU_OPEN)
    s.load_static(S_MENU_SEL); s.call("__DP_SPAWN_GARAGE_VEH")

    s.label(lbl_sm_end)
    s.ret(0, 0)

    # =========================================================
    # __TICK_PHONE_IN_CAR() -> moves 3D phone away from right-side car buttons when in a vehicle!
    # locals: 2=x, 3=y, 4=z
    # =========================================================
    s.func("__TICK_PHONE_IN_CAR", params=0, num_locals=3)
    l_ph_end = s.new_label("ph_end")
    l_ph_onfoot = s.new_label("ph_onfoot")
    l_ph_already = s.new_label("ph_already")

    # Only act when cellphone_flashhand thread is running (phone is out)
    s.push_hash("cellphone_flashhand")
    s.native("GET_NUMBER_OF_THREADS_RUNNING_THE_SCRIPT_WITH_THIS_HASH", 1, 1)
    s.push_int(0); s.igt_jz(l_ph_onfoot)

    # Read current phone 3D coordinates into locals 2, 3, 4
    s.addr_local(2); s.native("GET_MOBILE_PHONE_POSITION", 1, 0)

    # Check if player is inside any vehicle
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(0)
    s.native("IS_PED_IN_ANY_VEHICLE", 2, 1); s.jz(l_ph_onfoot)

    # In vehicle: only reposition when phone is on-screen (y > -45.0) AND on right side (x > 5.0)
    s.load_local(3); s.push_float(-45.0); s.fgt(); s.jz(l_ph_end)
    s.load_local(2); s.push_float(5.0); s.fgt(); s.jz(l_ph_end)

    # Save original on-foot position once before moving
    s.load_static(S_PH_MOVED); s.push_int(0); s.ieq_jz(l_ph_already)
    s.load_local(2); s.store_static(S_PH_ORIG_X)
    s.load_local(3); s.store_static(S_PH_ORIG_Y)
    s.load_local(4); s.store_static(S_PH_ORIG_Z)
    s.push_int(1); s.store_static(S_PH_MOVED)
    s.label(l_ph_already)

    # Move phone to clear upper-left-center: newX = origX * -0.45, newY = origY + 22.0, newZ = origZ
    s.load_local(2); s.push_float(-0.45); s.fmul()
    s.load_local(3); s.push_float(22.0); s.fadd()
    s.load_local(4)
    s.native("SET_MOBILE_PHONE_POSITION", 3, 0)
    s.j(l_ph_end)

    # On foot (or phone closed): restore original right-side position if we previously moved it
    s.label(l_ph_onfoot)
    s.load_static(S_PH_MOVED); s.jz(l_ph_end)
    s.push_int(0); s.store_static(S_PH_MOVED)
    s.push_hash("cellphone_flashhand")
    s.native("GET_NUMBER_OF_THREADS_RUNNING_THE_SCRIPT_WITH_THIS_HASH", 1, 1)
    s.push_int(0); s.igt_jz(l_ph_end)
    s.load_static(S_PH_ORIG_X)
    s.load_static(S_PH_ORIG_Y)
    s.load_static(S_PH_ORIG_Z)
    s.native("SET_MOBILE_PHONE_POSITION", 3, 0)

    s.label(l_ph_end)
    s.ret(0, 0)

    # =========================================================
    # __TICK_PM_PULSE() -> 100% CONFLICT-FREE 2-Pulse Base-8 decoder (0..63 = 64 commands!)
    # Uses PageDown(207) + PageUp(208) held simultaneously; aborts if Aim/Attack/Brake/Gas held.
    # Each digit d in 0..7 is held for (d+1)*85ms (tolerance +/-42ms), separated by 140ms gap.
    # locals: 2=digit, 3=now, 4=dt
    # =========================================================
    s.func("__TICK_PM_PULSE", params=0, num_locals=3)
    l_pp_end = s.new_label("pp_end")
    l_pp_rel = s.new_label("pp_rel")
    l_pp_abort = s.new_label("pp_abort")
    l_pp_lo = s.new_label("pp_lo")

    # Timeout state=1 back to 0 if > 1400ms elapsed since pulse 1 ended
    l_pp_no_to = s.new_label("pp_noto")
    s.load_static(S_PM_STATE); s.push_int(1); s.ieq_jz(l_pp_no_to)
    s.load_static(S_PM_HOLD_START); s.push_int(0); s.ieq_jz(l_pp_no_to)
    s.native("GET_GAME_TIMER", 0, 1); s.load_static(S_PM_GAP_T); s.isub()
    s.push_int(1400); s.igt_jz(l_pp_no_to)
    s.push_int(0); s.store_static(S_PM_STATE)
    s.label(l_pp_no_to)

    # Abort immediately if player is actually pressing Aim(25), Attack(24), Brake(72) or Gas(71)
    for conflict_ctrl in (25, 24, 72, 71):
        s.push_int(0); s.push_int(conflict_ctrl); s.native("IS_DISABLED_CONTROL_PRESSED", 2, 1)
        s.inot(); s.jz(l_pp_abort)

    # Both PageDown(207) AND PageUp(208) must be held simultaneously by PoliceOverlay!
    s.push_int(0); s.push_int(207); s.native("IS_DISABLED_CONTROL_PRESSED", 2, 1); s.jz(l_pp_rel)
    s.push_int(0); s.push_int(208); s.native("IS_DISABLED_CONTROL_PRESSED", 2, 1); s.jz(l_pp_rel)

    # Both keys held cleanly: record start timestamp if not already recording
    s.load_static(S_PM_HOLD_START); s.push_int(0); s.ieq_jz(l_pp_end)
    s.native("GET_GAME_TIMER", 0, 1); s.store_static(S_PM_HOLD_START)
    s.j(l_pp_end)

    # Conflict button pressed -> cancel any partial pulse without firing!
    s.label(l_pp_abort)
    s.push_int(0); s.store_static(S_PM_HOLD_START)
    s.push_int(0); s.store_static(S_PM_STATE)
    s.j(l_pp_end)

    # Keys released: if we were recording, decode digit d = clamp((dt - 43) / 85, 0, 7)
    s.label(l_pp_rel)
    s.load_static(S_PM_HOLD_START); s.push_int(0); s.igt_jz(l_pp_end)
    s.native("GET_GAME_TIMER", 0, 1); s.store_local(3)
    s.load_local(3); s.load_static(S_PM_HOLD_START); s.isub(); s.store_local(4)
    s.push_int(0); s.store_static(S_PM_HOLD_START)
    # Ignore accidental micro-glitches < 35ms
    s.load_local(4); s.push_int(35); s.ige_jz(l_pp_end)

    # Compute digit 0..7
    l_d_pos = s.new_label("pp_dpos")
    l_d_cap = s.new_label("pp_dcap")
    s.load_local(4); s.push_int(43); s.isub(); s.push_int(85); s.idiv(); s.store_local(2)
    s.load_local(2); s.push_int(0); s.ilt_jz(l_d_pos)
    s.push_int(0); s.store_local(2)
    s.label(l_d_pos)
    s.load_local(2); s.push_int(7); s.igt_jz(l_d_cap)
    s.push_int(7); s.store_local(2)
    s.label(l_d_cap)

    # State 0 -> store HI digit and wait for LO pulse; State 1 -> compute HI*8 + LO & dispatch!
    s.load_static(S_PM_STATE); s.push_int(0); s.ieq_jz(l_pp_lo)
    s.load_local(2); s.store_static(S_PM_HI)
    s.push_int(1); s.store_static(S_PM_STATE)
    s.load_local(3); s.store_static(S_PM_GAP_T)
    s.j(l_pp_end)

    s.label(l_pp_lo)
    s.push_int(0); s.store_static(S_PM_STATE)
    s.load_static(S_PM_HI); s.push_int(8); s.imul(); s.load_local(2); s.iadd()
    s.call("__HANDLE_PM_EX")

    s.label(l_pp_end)
    s.ret(0, 0)

    # =========================================================
    # __PM_SPAWN_VEH(idx: local 0) -> Spawns any of the 20 BR Police vehicles 6.5m in front!
    # locals: 3=hash, 4..6=pos, 7=h, 8=veh
    # =========================================================
    s.func("__PM_SPAWN_VEH", params=1, num_locals=6)
    l_pv_end = s.new_label("pv_end")
    l_pv_go = s.new_label("pv_go")
    pv_lbls = [s.new_label(f"pv_{i}") for i in range(len(ALL_BR_VEHICLES))]
    s.load_local(0); s.switch([(i, pv_lbls[i]) for i in range(len(ALL_BR_VEHICLES))])
    s.j(l_pv_end)
    for i, (vname, vmodel) in enumerate(ALL_BR_VEHICLES):
        s.label(pv_lbls[i])
        s.push_hash(vmodel); s.store_local(3)
        s.j(l_pv_go)
    s.label(l_pv_go)
    s.load_local(3); s.call("__LOAD_MODEL"); s.jz(l_pv_end)
    s.native("PLAYER_PED_ID", 0, 1); s.push_float(0.0); s.push_float(6.5); s.push_float(0.5)
    s.native("GET_OFFSET_FROM_ENTITY_IN_WORLD_COORDS", 4, 3); s.store_vec3_local(4)
    s.native("PLAYER_PED_ID", 0, 1); s.native("GET_ENTITY_HEADING", 1, 1); s.store_local(7)
    s.load_local(3); s.load_vec3_local(4); s.load_local(7); s.push_int(1); s.push_int(0); s.push_int(0)
    s.native("CREATE_VEHICLE", 8, 1); s.store_local(8)
    s.load_local(8); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(l_pv_end)
    s.load_local(8); s.push_float(5.0); s.native("SET_VEHICLE_ON_GROUND_PROPERLY", 2, 1); s.drop()
    s.load_local(8); s.push_float(0.0); s.native("SET_VEHICLE_DIRT_LEVEL", 2, 0)
    s.load_local(8); s.push_int(1); s.push_int(1); s.push_int(0); s.native("SET_VEHICLE_ENGINE_ON", 4, 0)
    s.load_local(3); s.native("SET_MODEL_AS_NO_LONGER_NEEDED", 1, 0)
    s.addr_local(8); s.native("SET_VEHICLE_AS_NO_LONGER_NEEDED", 1, 0)
    s.push_str("SELECT"); s.push_str("HUD_FRONTEND_DEFAULT_SOUNDSET"); s.call("__SOUND")
    emit_notify_str(s, "~b~VIATURA BR:~w~ Viatura entregue a sua frente! Entre para patrulhar.")
    s.label(l_pv_end)
    s.ret(1, 0)

    # =========================================================
    # __HANDLE_PM_EX(cmd: local 0) -> Full 60-command dispatcher for PoliceOverlay submenus!
    # locals: 3=veh/ent, 4=tmp
    # =========================================================
    s.func("__HANDLE_PM_EX", params=1, num_locals=2)
    l_ex_end = s.new_label("ex_end")
    # Vehicle range 20..39
    l_not_veh = s.new_label("ex_nveh")
    s.load_local(0); s.push_int(20); s.ige_jz(l_not_veh)
    s.load_local(0); s.push_int(40); s.ilt_jz(l_not_veh)
    s.load_local(0); s.push_int(20); s.isub(); s.call("__PM_SPAWN_VEH")
    s.j(l_ex_end)
    s.label(l_not_veh)

    # EUP uniform range 40..45
    l_not_eup = s.new_label("ex_neup")
    s.load_local(0); s.push_int(40); s.ige_jz(l_not_eup)
    s.load_local(0); s.push_int(46); s.ilt_jz(l_not_eup)
    s.load_local(0); s.push_int(40); s.isub(); s.call("__DP_EQUIP_EUP")
    s.j(l_ex_end)
    s.label(l_not_eup)

    ex_ids = list(range(1, 20)) + list(range(46, 60))
    ex_lbls = {k: s.new_label(f"ex_{k}") for k in ex_ids}
    s.load_local(0); s.switch([(k, ex_lbls[k]) for k in ex_ids])
    s.j(l_ex_end)

    # 1..5: Specific COPOM Callouts
    for c_id in range(1, 6):
        s.label(ex_lbls[c_id])
        s.push_int(c_id); s.call("__START_CALLOUT")
        s.j(l_ex_end)
    # 6: Random COPOM Callout
    s.label(ex_lbls[6])
    s.push_int(1); s.push_int(6); s.native("GET_RANDOM_INT_IN_RANGE", 2, 1); s.call("__START_CALLOUT")
    s.j(l_ex_end)
    # 7: Toggle Auto Patrol
    s.label(ex_lbls[7])
    s.push_int(1); s.call("__HANDLE_CMD")
    s.j(l_ex_end)
    # 8: Cancel Callout
    s.label(ex_lbls[8])
    s.push_int(7); s.call("__HANDLE_CMD")
    s.j(l_ex_end)
    # 9: Dar Voz de Prisao
    s.label(ex_lbls[9])
    s.call("__CMD_SURRENDER")
    s.j(l_ex_end)
    # 10: Revistar Suspeito
    s.label(ex_lbls[10])
    s.call("__CMD_SEARCH")
    s.j(l_ex_end)
    # 11: Prender / Algemar
    s.label(ex_lbls[11])
    s.call("__CMD_ARREST")
    s.j(l_ex_end)
    # 12: Liberar Suspeito / Encerrar Abordagem
    s.label(ex_lbls[12])
    l_rel_no_st = s.new_label("rel_nost")
    s.load_static(S_STOPPED_PED); s.store_local(3)
    s.load_local(3); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(l_rel_no_st)
    s.load_local(3); s.push_int(0); s.native("SET_ENABLE_HANDCUFFS", 2, 0)
    s.load_local(3); s.push_int(0); s.native("SET_ENTITY_INVINCIBLE", 2, 0)
    s.load_local(3); s.push_int(0); s.native("SET_BLOCKING_OF_NON_TEMPORARY_EVENTS", 2, 0)
    s.load_local(3); s.native("CLEAR_PED_TASKS", 1, 0)
    s.load_local(3); s.push_float(10.0); s.push_int(10); s.native("TASK_WANDER_STANDARD", 3, 0)
    s.addr_static(S_STOPPED_PED); s.native("SET_PED_AS_NO_LONGER_NEEDED", 1, 0)
    s.push_int(0); s.store_static(S_STOPPED_PED)
    s.label(l_rel_no_st)
    s.push_int(0); s.store_static(S_SURRENDERED)
    emit_notify_str(s, "~g~PM:~w~ Cidadao / abordado liberado para seguir caminho.")
    s.j(l_ex_end)
    # 13: Ir para Delegacia Central (Entrega Preso / DP)
    s.label(ex_lbls[13])
    l_tp13_p = s.new_label("tp13_p")
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.native("IS_PED_IN_ANY_VEHICLE", 2, 1); s.jz(l_tp13_p)
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.native("GET_VEHICLE_PED_IS_IN", 2, 1); s.store_local(3)
    s.load_local(3); s.push_float(407.0); s.push_float(-984.0); s.push_float(29.5); s.push_int(0); s.push_int(0); s.push_int(0)
    s.native("SET_ENTITY_COORDS_NO_OFFSET", 7, 0)
    s.j(l_ex_end)
    s.label(l_tp13_p)
    s.native("PLAYER_PED_ID", 0, 1); s.push_float(428.0); s.push_float(-981.0); s.push_float(30.7); s.push_int(0); s.push_int(0); s.push_int(0)
    s.native("SET_ENTITY_COORDS_NO_OFFSET", 7, 0)
    s.j(l_ex_end)
    # 14..19: Backup & Partners
    s.label(ex_lbls[14]); s.call("__CMD_PARTNER"); s.j(l_ex_end)
    s.label(ex_lbls[15]); s.push_int(0); s.call("__CMD_BACKUP"); s.j(l_ex_end)
    s.label(ex_lbls[16]); s.push_int(1); s.call("__CMD_BACKUP"); s.j(l_ex_end)
    s.label(ex_lbls[17]); s.push_int(2); s.call("__CMD_BACKUP"); s.j(l_ex_end)
    s.label(ex_lbls[18]); s.push_int(13); s.call("__HANDLE_CMD"); s.j(l_ex_end)
    s.label(ex_lbls[19]); s.push_int(14); s.call("__HANDLE_CMD"); s.j(l_ex_end)

    # 46..49: Classic Ped Models
    for cid, pmodel, plbl in [
        (46, "s_m_y_cop_01",     "Policial PM Classico equipado!"),
        (47, "s_m_y_swat_01",    "Tatico SWAT / BOPE equipado!"),
        (48, "s_m_y_hwaycop_01", "Policial Rodoviario equipado!"),
        (49, "player_zero",      "Personagem restaurado para Michael!"),
    ]:
        s.label(ex_lbls[cid])
        s.push_hash(pmodel); s.call("__LOAD_MODEL"); s.drop()
        s.native("PLAYER_ID", 0, 1); s.push_hash(pmodel); s.native("SET_PLAYER_MODEL", 2, 0)
        s.push_int(0); s.native("WAIT", 1, 0)
        s.native("PLAYER_PED_ID", 0, 1); s.native("SET_PED_DEFAULT_COMPONENT_VARIATION", 1, 0)
        s.push_hash(pmodel); s.native("SET_MODEL_AS_NO_LONGER_NEEDED", 1, 0)
        if cid != 49:
            s.call("__EQUIP_POLICE_KIT")
        emit_notify_str(s, f"~b~Vestiario PM:~w~ {plbl}")
        s.j(l_ex_end)

    # 50: Toggle On/Off Duty
    s.label(ex_lbls[50])
    l_ex_go_on = s.new_label("ex_go_on")
    s.load_static(S_ON_DUTY); s.jz(l_ex_go_on)
    s.push_int(15); s.call("__HANDLE_CMD")
    s.j(l_ex_end)
    s.label(l_ex_go_on)
    s.push_int(1); s.store_static(S_ON_DUTY)
    s.call("__SETUP_RELATIONS")
    s.call("__EQUIP_POLICE_KIT")
    s.push_int(0); s.native("SET_MAX_WANTED_LEVEL", 1, 0)
    s.native("PLAYER_ID", 0, 1); s.native("CLEAR_PLAYER_WANTED_LEVEL", 1, 0)
    emit_notify_str(s, "~b~COPOM PM:~w~ Voce entrou em servico! Patrulha manual pronta.")
    s.j(l_ex_end)

    # 51: Kit Policial Completo
    s.label(ex_lbls[51])
    s.call("__EQUIP_POLICE_KIT")
    emit_notify_str(s, "~b~PM:~w~ Kit Policial completo (Armas + Taser + Colete) equipado!")
    s.j(l_ex_end)

    # 52: Consertar e Limpar Viatura Atual
    s.label(ex_lbls[52])
    l_ex_nv52 = s.new_label("ex_nv52")
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.native("IS_PED_IN_ANY_VEHICLE", 2, 1); s.jz(l_ex_nv52)
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.native("GET_VEHICLE_PED_IS_IN", 2, 1); s.store_local(3)
    s.load_local(3); s.native("SET_VEHICLE_FIXED", 1, 0)
    s.load_local(3); s.push_float(0.0); s.native("SET_VEHICLE_DIRT_LEVEL", 2, 0)
    emit_notify_str(s, "~g~Viatura:~w~ Consertada e limpa!")
    s.j(l_ex_end)
    s.label(l_ex_nv52)
    emit_notify_str(s, "~y~Viatura:~w~ Entre em uma viatura primeiro.")
    s.j(l_ex_end)

    # 53: Ligar / Desligar Sirene (Giroflex)
    s.label(ex_lbls[53])
    l_ex_nv53 = s.new_label("ex_nv53")
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.native("IS_PED_IN_ANY_VEHICLE", 2, 1); s.jz(l_ex_nv53)
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.native("GET_VEHICLE_PED_IS_IN", 2, 1); s.store_local(3)
    s.load_local(3); s.load_local(3); s.native("IS_VEHICLE_SIREN_ON", 1, 1); s.inot()
    s.native("SET_VEHICLE_SIREN", 2, 0)
    emit_notify_str(s, "~b~Giroflex:~w~ Sirene alternada!")
    s.j(l_ex_end)
    s.label(l_ex_nv53)
    emit_notify_str(s, "~y~Giroflex:~w~ Entre em uma viatura primeiro.")
    s.j(l_ex_end)

    # 54: Desvirar Viatura
    s.label(ex_lbls[54])
    l_ex_nv54 = s.new_label("ex_nv54")
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.native("IS_PED_IN_ANY_VEHICLE", 2, 1); s.jz(l_ex_nv54)
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.native("GET_VEHICLE_PED_IS_IN", 2, 1); s.store_local(3)
    s.load_local(3); s.push_float(5.0); s.native("SET_VEHICLE_ON_GROUND_PROPERLY", 2, 1); s.drop()
    emit_notify_str(s, "~g~Viatura:~w~ Desvirada!")
    s.j(l_ex_end)
    s.label(l_ex_nv54)
    emit_notify_str(s, "~y~Viatura:~w~ Entre em uma viatura primeiro.")
    s.j(l_ex_end)

    # 55..58: Teleportes Delegacias & Prisao
    for cid, tx, ty, tz, tname in [
        (55,  407.0,  -984.0, 29.5, "Delegacia Central (Mission Row)"),
        (56, 1853.0,  3686.0, 34.3, "DP Sandy Shores"),
        (57, -446.0,  6014.0, 31.7, "DP Paleto Bay"),
        (58, 1846.0,  2585.0, 45.7, "Prisao Bolingbroke"),
    ]:
        s.label(ex_lbls[cid])
        l_tp_ped = s.new_label(f"extp_{cid}")
        s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.native("IS_PED_IN_ANY_VEHICLE", 2, 1); s.jz(l_tp_ped)
        s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.native("GET_VEHICLE_PED_IS_IN", 2, 1); s.store_local(3)
        s.load_local(3); s.push_float(tx); s.push_float(ty); s.push_float(tz); s.push_int(0); s.push_int(0); s.push_int(0)
        s.native("SET_ENTITY_COORDS_NO_OFFSET", 7, 0)
        emit_notify_str(s, f"~b~Teleporte:~w~ {tname}")
        s.j(l_ex_end)
        s.label(l_tp_ped)
        s.native("PLAYER_PED_ID", 0, 1); s.push_float(tx); s.push_float(ty); s.push_float(tz); s.push_int(0); s.push_int(0); s.push_int(0)
        s.native("SET_ENTITY_COORDS_NO_OFFSET", 7, 0)
        emit_notify_str(s, f"~b~Teleporte:~w~ {tname}")
        s.j(l_ex_end)

    # 59: Limpar Nivel de Procurado (0 Estrelas)
    s.label(ex_lbls[59])
    s.push_int(0); s.native("SET_MAX_WANTED_LEVEL", 1, 0)
    s.native("PLAYER_ID", 0, 1); s.native("CLEAR_PLAYER_WANTED_LEVEL", 1, 0)
    s.native("PLAYER_ID", 0, 1); s.push_int(1); s.native("SET_POLICE_IGNORE_PLAYER", 2, 0)
    emit_notify_str(s, "~g~COPOM:~w~ Nivel de procurado zerado (0 estrelas)!")

    s.label(l_ex_end)
    s.ret(1, 0)

    # =========================================================
    # __CMD_PARTNER() -> Spawns up to 2 PM partners who join player's group & enter your car!
    # locals: 2=slot_idx(0/1/2=recall), 3=ped_hash, 4=ped, 5=veh, 6=seat, 7=grp, 8..10=pos, 11=spd
    # =========================================================
    s.func("__CMD_PARTNER", params=0, num_locals=10)
    l_pt_end = s.new_label("pt_end")
    l_pt_try1 = s.new_label("pt_try1")
    l_pt_recall = s.new_label("pt_recall")
    l_pt_spawn = s.new_label("pt_spawn")

    # Configure player group first
    s.native("PLAYER_ID", 0, 1); s.native("GET_PLAYER_GROUP", 1, 1); s.store_local(7)
    s.load_local(7); s.push_int(0); s.native("SET_GROUP_FORMATION", 2, 0)
    s.load_local(7); s.push_float(999.0); s.native("SET_GROUP_SEPARATION_RANGE", 2, 0)

    # Check if Partner 0 slot is free or dead
    s.load_static(S_PARTNER_0); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(l_pt_spawn)
    s.load_static(S_PARTNER_0); s.push_int(0); s.native("IS_ENTITY_DEAD", 2, 1); s.inot(); s.jz(l_pt_spawn)
    s.j(l_pt_try1)

    s.label(l_pt_spawn)
    s.push_int(0); s.store_local(2)
    s.push_hash("s_m_y_cop_01"); s.store_local(3)
    l_pt_do = s.new_label("pt_do")
    s.j(l_pt_do)

    # Check if Partner 1 slot is free or dead
    s.label(l_pt_try1)
    l_pt_s1 = s.new_label("pt_s1")
    s.load_static(S_PARTNER_1); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(l_pt_s1)
    s.load_static(S_PARTNER_1); s.push_int(0); s.native("IS_ENTITY_DEAD", 2, 1); s.inot(); s.jz(l_pt_s1)
    s.j(l_pt_recall)

    s.label(l_pt_s1)
    s.push_int(1); s.store_local(2)
    s.push_hash("s_m_y_swat_01"); s.store_local(3)

    # Spawn partner in slot local(2)
    s.label(l_pt_do)
    s.load_local(3); s.call("__LOAD_MODEL"); s.jz(l_pt_end)
    s.native("PLAYER_PED_ID", 0, 1); s.push_float(2.4); s.push_float(0.5); s.push_float(0.0)
    s.native("GET_OFFSET_FROM_ENTITY_IN_WORLD_COORDS", 4, 3); s.store_vec3_local(8)
    s.push_int(6); s.load_local(3); s.load_vec3_local(8); s.push_float(0.0); s.push_int(1); s.push_int(1)
    s.native("CREATE_PED", 8, 1); s.store_local(4)
    s.load_local(3); s.native("SET_MODEL_AS_NO_LONGER_NEEDED", 1, 0)
    s.load_local(4); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(l_pt_end)

    # Store in slot 0 or 1 + buddy blip
    l_st_p1 = s.new_label("pt_stp1")
    l_st_pd = s.new_label("pt_stpd")
    s.load_local(2); s.push_int(0); s.ieq_jz(l_st_p1)
    emit_remove_blip_static(S_PT_BLIP_0)
    s.load_local(4); s.store_static(S_PARTNER_0)
    s.load_local(4); s.native("ADD_BLIP_FOR_ENTITY", 1, 1); s.store_static(S_PT_BLIP_0)
    s.load_static(S_PT_BLIP_0); s.push_int(3); s.native("SET_BLIP_COLOUR", 2, 0)
    s.load_static(S_PT_BLIP_0); s.push_float(0.75); s.native("SET_BLIP_SCALE", 2, 0)
    s.j(l_st_pd)
    s.label(l_st_p1)
    emit_remove_blip_static(S_PT_BLIP_1)
    s.load_local(4); s.store_static(S_PARTNER_1)
    s.load_local(4); s.native("ADD_BLIP_FOR_ENTITY", 1, 1); s.store_static(S_PT_BLIP_1)
    s.load_static(S_PT_BLIP_1); s.push_int(3); s.native("SET_BLIP_COLOUR", 2, 0)
    s.load_static(S_PT_BLIP_1); s.push_float(0.75); s.native("SET_BLIP_SCALE", 2, 0)
    s.label(l_st_pd)

    # Arm with NON-LETHAL Stun Gun (Taser) so partners subdue criminals instead of killing them!
    s.load_local(4); s.push_int(1); s.native("SET_PED_AS_COP", 2, 0)
    s.load_local(4); s.load_static(S_COP_REL_GRP); s.native("SET_PED_RELATIONSHIP_GROUP_HASH", 2, 0)
    s.load_local(4); s.load_local(7); s.native("SET_PED_AS_GROUP_MEMBER", 2, 0)
    s.load_local(4); s.push_int(1); s.native("SET_PED_NEVER_LEAVES_GROUP", 2, 0)
    s.load_local(4); s.push_int(46); s.push_int(1); s.native("SET_PED_COMBAT_ATTRIBUTES", 3, 0)
    s.load_local(4); s.push_int(2); s.push_int(1); s.native("SET_PED_COMBAT_ATTRIBUTES", 3, 0)
    s.load_local(4); s.push_int(2); s.native("SET_PED_COMBAT_ABILITY", 2, 0)
    s.load_local(4); s.push_int(250); s.native("SET_ENTITY_HEALTH", 2, 0)
    s.load_local(4); s.push_int(100); s.native("SET_PED_ARMOUR", 2, 0)
    s.load_local(4); s.push_hash("WEAPON_STUNGUN"); s.push_int(999); s.push_int(0); s.push_int(1)
    s.native("GIVE_WEAPON_TO_PED", 5, 0)
    s.load_local(4); s.push_hash("WEAPON_STUNGUN"); s.push_int(1)
    s.native("SET_CURRENT_PED_WEAPON", 3, 0)

    # If player is in a vehicle, put partner right into the next free passenger seat!
    l_pt_foot = s.new_label("pt_foot")
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.native("IS_PED_IN_ANY_VEHICLE", 2, 1); s.jz(l_pt_foot)
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.native("GET_VEHICLE_PED_IS_IN", 2, 1); s.store_local(5)
    s.push_int(-2); s.store_local(6)
    for seat_try in (0, 1, 2):
        l_sf = s.new_label(f"pt_sf_{seat_try}")
        s.load_local(6); s.push_int(-2); s.ieq_jz(l_sf)
        s.load_local(5); s.push_int(seat_try); s.native("IS_VEHICLE_SEAT_FREE", 2, 1); s.jz(l_sf)
        s.push_int(seat_try); s.store_local(6)
        s.label(l_sf)
    s.load_local(6); s.push_int(-2); s.ine(); s.jz(l_pt_foot)
    # If car moving >= 2.5 m/s -> warp straight into seat; else walk & open door!
    l_pt_walk = s.new_label("pt_walk")
    s.load_local(5); s.native("GET_ENTITY_SPEED", 1, 1); s.push_float(2.5); s.fge(); s.jz(l_pt_walk)
    s.load_local(4); s.load_local(5); s.load_local(6); s.native("SET_PED_INTO_VEHICLE", 3, 0)
    s.j(l_pt_foot)
    s.label(l_pt_walk)
    s.load_local(4); s.load_local(5); s.push_int(10000); s.load_local(6); s.push_float(2.0); s.push_int(1); s.push_int(0)
    s.native("TASK_ENTER_VEHICLE", 7, 0)

    s.label(l_pt_foot)
    s.push_str("SELECT"); s.push_str("HUD_FRONTEND_DEFAULT_SOUNDSET"); s.call("__SOUND")
    emit_notify_str(s, "~b~PARCEIRO PM:~w~ Companheiro integrado a sua equipe! Ele entra no seu carro e da cobertura.")
    s.j(l_pt_end)

    # Recall both existing partners into player's car (or beside player) + heal!
    s.label(l_pt_recall)
    for seat_idx, p_st in [(0, S_PARTNER_0), (1, S_PARTNER_1)]:
        l_rn = s.new_label(f"pt_rn_{seat_idx}")
        s.load_static(p_st); s.store_local(4)
        s.load_local(4); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(l_rn)
        s.load_local(4); s.push_int(250); s.native("SET_ENTITY_HEALTH", 2, 0)
        s.load_local(4); s.push_int(100); s.native("SET_PED_ARMOUR", 2, 0)
        s.load_local(4); s.load_local(7); s.native("SET_PED_AS_GROUP_MEMBER", 2, 0)
        l_rfoot = s.new_label(f"pt_rf_{seat_idx}")
        s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.native("IS_PED_IN_ANY_VEHICLE", 2, 1); s.jz(l_rfoot)
        s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.native("GET_VEHICLE_PED_IS_IN", 2, 1); s.store_local(5)
        s.load_local(5); s.push_int(seat_idx); s.native("IS_VEHICLE_SEAT_FREE", 2, 1); s.jz(l_rn)
        s.load_local(4); s.load_local(5); s.push_int(seat_idx); s.native("SET_PED_INTO_VEHICLE", 3, 0)
        s.j(l_rn)
        s.label(l_rfoot)
        s.native("PLAYER_PED_ID", 0, 1); s.push_float(2.0 + seat_idx); s.push_float(0.0); s.push_float(0.0)
        s.native("GET_OFFSET_FROM_ENTITY_IN_WORLD_COORDS", 4, 3); s.store_vec3_local(8)
        s.load_local(4); s.load_vec3_local(8); s.push_int(0); s.push_int(0); s.push_int(0); s.push_int(1)
        s.native("SET_ENTITY_COORDS", 8, 0)
        s.label(l_rn)
    emit_notify_str(s, "~b~PARCEIROS PM:~w~ Equipe reagrupada na viatura com vida/colete restaurados!")

    s.label(l_pt_end)
    s.ret(0, 0)

    # =========================================================
    # __CMD_SEARCH() -> Revistar Suspeito / Pedestre (Busca Pessoal StopThePed!)
    # locals: 2=target, 3=dist, 4..6=ppos, 7=roll
    # =========================================================
    s.func("__CMD_SEARCH", params=0, num_locals=6)
    l_sr_found = s.new_label("sr_found")
    l_sr_none = s.new_label("sr_none")
    l_sr_end = s.new_label("sr_end")
    s.push_int(0); s.store_local(2)

    # 1. Check active callout suspects & stopped ped first (<15m)
    for p_st in (S_SUS_PED_0, S_SUS_PED_1, S_SUS_PED_2, S_STOPPED_PED):
        l_sn = s.new_label("sr_chk")
        s.load_static(p_st); s.store_local(2)
        s.load_local(2); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(l_sn)
        s.load_local(2); s.push_int(0); s.native("IS_ENTITY_DEAD", 2, 1); s.inot(); s.jz(l_sn)
        s.load_local(2); s.call("__DIST_TO_PLAYER"); s.store_local(3)
        s.load_local(3); s.push_float(15.0); s.flt(); s.jz(l_sn)
        s.j(l_sr_found)
        s.label(l_sn)

    # 2. Fallback: closest pedestrian on the street (<10m, ignoring player & partners)
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(1); s.native("GET_ENTITY_COORDS", 2, 3); s.store_vec3_local(4)
    s.push_int(0); s.store_local(2)
    s.load_vec3_local(4); s.push_float(10.0); s.push_int(1); s.push_int(0); s.addr_local(2); s.push_int(0); s.push_int(1); s.push_int(-1)
    s.native("GET_CLOSEST_PED", 10, 1); s.jz(l_sr_none)
    s.load_local(2); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(l_sr_none)
    s.load_local(2); s.native("PLAYER_PED_ID", 0, 1); s.ine(); s.jz(l_sr_none)
    s.load_local(2); s.load_static(S_PARTNER_0); s.ine(); s.jz(l_sr_none)
    s.load_local(2); s.load_static(S_PARTNER_1); s.ine(); s.jz(l_sr_none)
    s.load_local(2); s.push_int(0); s.native("IS_ENTITY_DEAD", 2, 1); s.inot(); s.jz(l_sr_none)
    s.load_local(2); s.store_static(S_STOPPED_PED)

    s.label(l_sr_found)
    # Disarm & keep hands up during frisk!
    s.load_local(2); s.push_int(1); s.native("REMOVE_ALL_PED_WEAPONS", 2, 0)
    s.load_local(2); s.push_int(1); s.native("SET_BLOCKING_OF_NON_TEMPORARY_EVENTS", 2, 0)
    s.load_local(2); s.push_int(30000); s.native("PLAYER_PED_ID", 0, 1); s.push_int(-1); s.push_int(0)
    s.native("TASK_HANDS_UP", 5, 0)
    s.push_str("SELECT"); s.push_str("HUD_FRONTEND_DEFAULT_SOUNDSET"); s.call("__SOUND")

    # Random realistic Brazilian Police search result (0..4)
    s.push_int(0); s.push_int(5); s.native("GET_RANDOM_INT_IN_RANGE", 2, 1); s.store_local(7)
    sr_cases = [
        ("~r~REVISTA PESSOAL:~w~ Pistola .380 raspada + 12 pinos de cocaina apreendidos!",
         "~r~FLAGRANTE!~w~ Arma ilegal e entorpecentes encontrados - use 'Prender / Algemar'!"),
        ("~r~REVISTA PESSOAL:~w~ Celular com alerta de roubo (BO ativo no COPOM) + faca tatica!",
         "~r~FLAGRANTE!~w~ Celular roubado confirmado no COPOM - pode algemar o suspeito!"),
        ("~y~CONSULTA COPOM:~w~ Mandado de prisao em aberto encontrado no RG do abordado!",
         "~y~PROCURADO!~w~ Mandado de prisao ativo - use 'Prender / Algemar'!"),
        ("~y~REVISTA PESSOAL:~w~ 40g de maconha e dinheiro sem procedencia apreendidos (desarmado).",
         "~y~ILICITO APREENDIDO!~w~ Drogas encontradas na revista - decida se vai prender."),
        ("~g~REVISTA PESSOAL:~w~ Nada ilicito encontrado. Documentacao OK - cidadao liberado.",
         "~g~NADA ILICITO:~w~ Revista limpa, sem armas ou mandados em aberto."),
    ]
    sr_lbls = [s.new_label(f"sr_r{i}") for i in range(len(sr_cases))]
    s.load_local(7); s.switch([(i, sr_lbls[i]) for i in range(len(sr_cases))])
    s.j(sr_lbls[0])
    for i, (notif, sub) in enumerate(sr_cases):
        s.label(sr_lbls[i])
        emit_notify_str(s, notif)
        emit_sub_str(s, sub, 6000)
        s.j(l_sr_end)

    s.label(l_sr_none)
    emit_notify_str(s, "~y~PM:~w~ Aproxime-se mais (<10m) de um suspeito ou cidadao para revistar!")

    s.label(l_sr_end)
    s.ret(0, 0)

    # =========================================================
    # __TICK_ESCORT() -> Manages handcuffed prisoner (S_PRISONER_PED):
    # - Draws glowing yellow drop-off marker in front of Mission Row DP (407.0, -984.0, 29.2)
    # - Keeps prisoner seated in player's patrol car when driving
    # - Completes booking & awards arrest when player delivers prisoner to Delegacia (<14m)!
    # locals: 2=pr, 3..5=ppos, 6=dist_dp, 7=veh, 8=seat
    # =========================================================
    s.func("__TICK_ESCORT", params=0, num_locals=7)
    l_es_end = s.new_label("es_end")
    l_es_not_arrived = s.new_label("es_narr")
    l_es_no_veh = s.new_label("es_nveh")

    s.load_static(S_PRISONER_PED); s.store_local(2)
    s.load_local(2); s.jz(l_es_end)
    s.load_local(2); s.native("DOES_ENTITY_EXIST", 1, 1); s.jz(l_es_end)

    # Draw bright yellow 3D cylinder marker at Delegacia drop-off (407.0, -984.0, 28.2)
    s.push_int(1)
    s.push_float(407.0); s.push_float(-984.0); s.push_float(28.2)
    s.push_float(0.0); s.push_float(0.0); s.push_float(0.0)
    s.push_float(0.0); s.push_float(0.0); s.push_float(0.0)
    s.push_float(3.6); s.push_float(3.6); s.push_float(1.4)
    s.push_int(250); s.push_int(204); s.push_int(21); s.push_int(180)
    s.push_int(0); s.push_int(0); s.push_int(2); s.push_int(0)
    s.push_int(0); s.push_int(0); s.push_int(0)
    s.native("DRAW_MARKER", 24, 0)

    # Throttle heavy distance/vehicle checks to every 400ms
    s.native("GET_GAME_TIMER", 0, 1); s.load_static(S_ESCORT_TICK); s.isub()
    s.push_int(400); s.ige_jz(l_es_end)
    s.native("GET_GAME_TIMER", 0, 1); s.store_static(S_ESCORT_TICK)

    # Check player distance to Delegacia drop-off (407.0, -984.0, 29.2)
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(1); s.native("GET_ENTITY_COORDS", 2, 3); s.store_vec3_local(3)
    s.load_vec3_local(3); s.push_float(407.0); s.push_float(-984.0); s.push_float(29.2); s.push_int(1)
    s.native("GET_DISTANCE_BETWEEN_COORDS", 7, 1); s.store_local(6)
    s.load_local(6); s.push_float(14.5); s.flt(); s.jz(l_es_not_arrived)

    # ARRIVED AT DELEGACIA! Book prisoner into custody!
    emit_remove_blip_static(S_PRISONER_BLIP)
    emit_remove_blip_static(S_DP_DELIV_BLIP)
    s.addr_static(S_PRISONER_PED); s.native("DELETE_PED", 1, 0)
    s.push_int(0); s.store_static(S_PRISONER_PED)
    s.load_static(S_ARRESTS); s.push_int(1); s.iadd(); s.store_static(S_ARRESTS)
    s.push_str("SELECT"); s.push_str("HUD_FRONTEND_DEFAULT_SOUNDSET"); s.call("__SOUND")
    emit_notify_str(s, "~g~DELEGACIA PMESP:~w~ Preso entregue na carceragem com sucesso!")
    emit_sub_str(s, "~g~PRISAO CONCLUIDA!~w~ Suspeito entregue no DP. Otimo trabalho, oficial!", 5500)
    s.j(l_es_end)

    # Not yet at DP: if player gets into a car and prisoner isn't inside yet, put prisoner in back seat!
    s.label(l_es_not_arrived)
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.native("IS_PED_IN_ANY_VEHICLE", 2, 1); s.jz(l_es_no_veh)
    s.native("PLAYER_PED_ID", 0, 1); s.push_int(0); s.native("GET_VEHICLE_PED_IS_IN", 2, 1); s.store_local(7)
    s.load_local(2); s.load_local(7); s.push_int(0); s.native("IS_PED_IN_VEHICLE", 3, 1); s.inot(); s.jz(l_es_end)
    # Find free back seat (2, 1, 0)
    s.push_int(-2); s.store_local(8)
    for st_try in (2, 1, 0):
        l_esf = s.new_label(f"es_sf_{st_try}")
        s.load_local(8); s.push_int(-2); s.ieq_jz(l_esf)
        s.load_local(7); s.push_int(st_try); s.native("IS_VEHICLE_SEAT_FREE", 2, 1); s.jz(l_esf)
        s.push_int(st_try); s.store_local(8)
        s.label(l_esf)
    s.load_local(8); s.push_int(-2); s.ine(); s.jz(l_es_end)
    # If car is moving (>1.5) or prisoner fell >12m behind -> warp straight into back seat!
    l_es_walk = s.new_label("es_walk")
    s.load_local(7); s.native("GET_ENTITY_SPEED", 1, 1); s.push_float(1.5); s.fge(); s.jz(l_es_walk)
    s.load_local(2); s.load_local(7); s.load_local(8); s.native("SET_PED_INTO_VEHICLE", 3, 0)
    s.j(l_es_end)
    s.label(l_es_walk)
    s.load_local(2); s.load_local(7); s.push_int(10000); s.load_local(8); s.push_float(1.8); s.push_int(1); s.push_int(0)
    s.native("TASK_ENTER_VEHICLE", 7, 0)
    s.j(l_es_end)

    s.label(l_es_no_veh)
    s.label(l_es_end)
    s.ret(0, 0)

    return s.build_rsc7(verify=True)


if __name__ == "__main__":
    for b in range(4):
        blob, sf, gf = build_pm_bit(b)
        print(f"pm_b{b}.ysc compiled OK! rsc7={len(blob)} B, sys_flags={hex(sf)}")
    pb_blob, pb_sf, pb_gf = build_policia_br()
    print(f"policia_br.ysc compiled OK! rsc7={len(pb_blob)} B, sys_flags={hex(pb_sf)}")
