// Demo Preview Data & Starter Home Workout Presets

export function createHomeMachinePresets() {
  const now = Date.now();
  return [
    {
      id: "home-101",
      number: "101",
      category: "home",
      name: "ダンベルフロアプレス",
      bodyPart: "胸",
      description: "ヨガマットに仰向けになり、肘が床に軽く触れる位置までゆっくり下ろしてから押し上げる。",
      translations: {
        ja: { name: "ダンベルフロアプレス", bodyPart: "胸", description: "ヨガマットに仰向けになり、肘が床に軽く触れる位置までゆっくり下ろしてから押し上げる。" },
        "zh-CN": { name: "哑铃地板卧推", bodyPart: "胸部", description: "仰卧在瑜伽垫上，双肘呈 45° 缓慢下放至轻触地面，发力垂直推起，保护肩关节。" },
        en: { name: "Dumbbell Floor Press", bodyPart: "Chest", description: "Lie on a mat with elbows at 45°, lower smoothly until triceps tap the floor, then press up." },
        ko: { name: "덤벨 플로어 프레스", bodyPart: "가슴", description: "매트에 누워 팔꿈치를 45도로 유지하며 바닥에 가볍게 닿을 때까지 내린 뒤 밀어 올립니다." },
      },
      icon: "🦅",
      targetSets: 3,
      defaultWeight: 30,
      imageStorageUrl: "",
      updatedAt: now,
    },
    {
      id: "home-102",
      number: "102",
      category: "home",
      name: "チューブシーテッドロウ",
      bodyPart: "背中",
      description: "足裏にトレーニングチューブを掛け、胸を張って肘を後ろへ引き肩甲骨を寄せる。",
      translations: {
        ja: { name: "チューブシーテッドロウ", bodyPart: "背中", description: "足裏にトレーニングチューブを掛け、胸を張って肘を後ろへ引き肩甲骨を寄せる。" },
        "zh-CN": { name: "弹力带坐姿划船", bodyPart: "背部", description: "将弹力带绕过脚底，挺胸收腹，向后拉动双肘夹紧肩胛骨，顶峰停顿 1 秒。" },
        en: { name: "Band Seated Row", bodyPart: "Back", description: "Loop resistance band around feet, sit tall, pull elbows back and squeeze shoulder blades." },
        ko: { name: "밴드 시티드 로우", bodyPart: "등", description: "발바닥에 저항 밴드를 걸고 가슴을 편 상태에서 팔꿈치를 뒤로 당겨 견갑골을 조입니다." },
      },
      icon: "👐",
      targetSets: 3,
      defaultWeight: 25,
      imageStorageUrl: "",
      updatedAt: now,
    },
    {
      id: "home-103",
      number: "103",
      category: "home",
      name: "ダンベルゴブレットスクワット",
      bodyPart: "脚",
      description: "胸の前でダンベルを縦に抱え、太ももが床と平行になるまで腰を下ろす。",
      translations: {
        ja: { name: "ダンベルゴブレットスクワット", bodyPart: "脚", description: "胸の前でダンベルを縦に抱え、太ももが床と平行になるまで腰を下ろす。" },
        "zh-CN": { name: "哑铃高脚杯深蹲", bodyPart: "腿部", description: "双手托住哑铃置于胸前，双脚略宽于肩，下蹲至大腿与地面平行，脚跟发力起身。" },
        en: { name: "Dumbbell Goblet Squat", bodyPart: "Legs", description: "Hold a dumbbell vertically at chest height, squat to parallel, and drive up through heels." },
        ko: { name: "덤벨 고블릿 스쿼트", bodyPart: "다리", description: "가슴 앞에 덤벨을 세로로 들고 허벅지가 바닥과 평행할 때까지 앉았다가 일어납니다." },
      },
      icon: "🦵",
      targetSets: 3,
      defaultWeight: 35,
      imageStorageUrl: "",
      updatedAt: now,
    },
    {
      id: "home-104",
      number: "104",
      category: "home",
      name: "ダンベルサイドレイズ",
      bodyPart: "肩",
      description: "反動を使わず肘を軽く曲げたまま肩の高さまで真横に持ち上げる。",
      translations: {
        ja: { name: "ダンベルサイドレイズ", bodyPart: "肩", description: "反動を使わず肘を軽く曲げたまま肩の高さまで真横に持ち上げる。" },
        "zh-CN": { name: "居家哑铃侧平举", bodyPart: "肩部", description: "站姿核心收紧，双肘微屈向两侧平举至与肩同高，避免耸肩借力。" },
        en: { name: "Dumbbell Lateral Raise", bodyPart: "Shoulders", description: "Raise dumbbells smoothly to shoulder height with a soft elbow bend and zero swinging." },
        ko: { name: "덤벨 사이드 레터럴 레이즈", bodyPart: "어깨", description: "반동 없이 팔꿈치를 살짝 굽힌 상태로 어깨 높이까지 옆으로 들어 올립니다." },
      },
      icon: "💪",
      targetSets: 3,
      defaultWeight: 15,
      imageStorageUrl: "",
      updatedAt: now,
    },
    {
      id: "home-105",
      number: "105",
      category: "home",
      name: "ダンベルアームカール",
      bodyPart: "腕",
      description: "肘を体側に固定したまま前腕を巻き上げ、ゆっくり下ろす。",
      translations: {
        ja: { name: "ダンベルアームカール", bodyPart: "腕", description: "肘を体側に固定したまま前腕を巻き上げ、ゆっくり下ろす。" },
        "zh-CN": { name: "居家哑铃二头弯举", bodyPart: "手臂", description: "大臂贴紧身体两侧固定不动，控制节奏卷起哑铃并缓慢下放，避免晃腰。" },
        en: { name: "Dumbbell Bicep Curl", bodyPart: "Arms", description: "Keep elbows tucked at your sides, curl with controlled tempo and lower slowly." },
        ko: { name: "덤벨 바이셉 컬", bodyPart: "팔", description: "팔꿈치를 옆구리에 고정한 채 천천히 들어 올리고 이완하며 내립니다." },
      },
      icon: "💪",
      targetSets: 3,
      defaultWeight: 20,
      imageStorageUrl: "",
      updatedAt: now,
    },
    {
      id: "home-106",
      number: "106",
      category: "home",
      name: "アブローラー / クランチ",
      bodyPart: "腹",
      description: "背中を丸めた状態をキープし、腰を反らさずに体幹で引き戻す。",
      translations: {
        ja: { name: "アブローラー / クランチ", bodyPart: "腹", description: "背中を丸めた状態をキープし、腰を反らさずに体幹で引き戻す。" },
        "zh-CN": { name: "健腹轮 / 垫上卷腹", bodyPart: "腹部", description: "微含胸拱背保持骨盆后倾，呼气发力收紧腹直肌，切忌塌腰代偿。" },
        en: { name: "Ab Wheel / Mat Crunch", bodyPart: "Abs", description: "Maintain a hollow core and posterior pelvic tilt; exhale during contraction." },
        ko: { name: "AB 휠 / 매트 크런치", bodyPart: "복근", description: "허리가 꺾이지 않도록 복부에 힘을 유지하며 호흡을 내쉬면서 수축합니다." },
      },
      icon: "🍫",
      targetSets: 3,
      defaultWeight: 0,
      imageStorageUrl: "",
      updatedAt: now,
    },
  ];
}

export function createDemoMachines() {
  const now = Date.now();
  const gymMachines = [
    {
      id: "machine-8",
      number: "8",
      category: "gym",
      name: "チェストプレス",
      bodyPart: "胸",
      description: "シート高さを胸の中央に合わせ、肩甲骨を寄せて押し出す。",
      translations: {
        ja: { name: "チェストプレス", bodyPart: "胸", description: "シート高さを胸の中央に合わせ、肩甲骨を寄せて押し出す。" },
        "zh-CN": { name: "坐姿推胸", bodyPart: "胸部", description: "调节座椅使把手对齐胸中束，沉肩收紧肩胛骨，控制 2 秒慢放。" },
        en: { name: "Chest Press", bodyPart: "Chest", description: "Align handles with mid-chest, depress shoulders, and control a 2-second eccentric." },
        ko: { name: "체스트 프레스", bodyPart: "가슴", description: "시트 높이를 가슴 중앙에 맞추고 견갑골을 모은 상태로 밀어냅니다." },
      },
      icon: "🦅",
      targetSets: 3,
      defaultWeight: 140,
      imageStorageUrl: "",
      updatedAt: now,
    },
    {
      id: "machine-11a",
      number: "11a",
      category: "gym",
      name: "ペックフライ",
      bodyPart: "胸",
      description: "肘を軽く曲げたまま胸の前で円を描くように閉じる。",
      translations: {
        ja: { name: "ペックフライ", bodyPart: "胸", description: "肘を軽く曲げたまま胸の前で円を描くように閉じる。" },
        "zh-CN": { name: "蝴蝶机夹胸", bodyPart: "胸部", description: "双肘微屈固定角度，用胸大肌发力在胸前画弧线合拢，顶峰停顿 1 秒。" },
        en: { name: "Pec Fly", bodyPart: "Chest", description: "Keep a soft elbow bend and sweep arms together with a 1-second peak squeeze." },
        ko: { name: "펙 덱 플라이", bodyPart: "가슴", description: "팔꿈치를 살짝 굽힌 채 가슴 근육으로 호를 그리며 모아줍니다." },
      },
      icon: "🦅",
      targetSets: 3,
      defaultWeight: 90,
      imageStorageUrl: "",
      updatedAt: now,
    },
    {
      id: "machine-31",
      number: "31",
      category: "gym",
      name: "ラットプルダウン",
      bodyPart: "背中",
      description: "胸を張り、鎖骨へ向かってバーを垂直に引き下げる。",
      translations: {
        ja: { name: "ラットプルダウン", bodyPart: "背中", description: "胸を張り、鎖骨へ向かってバーを垂直に引き下げる。" },
        "zh-CN": { name: "高位下拉", bodyPart: "背部", description: "大腿卡紧挡板，挺胸沉肩将横杆拉至锁骨上方，感受背阔肌收缩。" },
        en: { name: "Lat Pulldown", bodyPart: "Back", description: "Lock thighs under pads, pull bar smoothly to upper chest while driving elbows down." },
        ko: { name: "랫 풀 다운", bodyPart: "등", description: "가슴을 펴고 팔꿈치를 아래로 당기며 바를 쇄골 쪽으로 내립니다." },
      },
      icon: "👐",
      targetSets: 3,
      defaultWeight: 130,
      imageStorageUrl: "",
      updatedAt: now,
    },
    {
      id: "machine-21",
      number: "21",
      category: "gym",
      name: "レッグプレス",
      bodyPart: "脚",
      description: "膝をロックさせず、かかと重心で力強く押し上げる。",
      translations: {
        ja: { name: "レッグプレス", bodyPart: "脚", description: "膝をロックさせず、かかと重心で力強く押し上げる。" },
        "zh-CN": { name: "腿举", bodyPart: "腿部", description: "双脚与肩同宽踩稳踏板，下放至膝盖 90 度，蹬起时膝关节保持微屈不锁死。" },
        en: { name: "Leg Press", bodyPart: "Legs", description: "Drive through mid-foot and heels; avoid locking knees at full extension." },
        ko: { name: "레그 프레스", bodyPart: "다리", description: "무릎이 완전히 잠기지 않도록 주의하며 발뒤꿈치로 밀어 올립니다." },
      },
      icon: "🦵",
      targetSets: 3,
      defaultWeight: 180,
      imageStorageUrl: "",
      updatedAt: now,
    },
    {
      id: "machine-4",
      number: "4",
      category: "gym",
      name: "ショルダープレス",
      bodyPart: "肩",
      description: "腰を反らさず耳の横から真上へプレスする。",
      translations: {
        ja: { name: "ショルダープレス", bodyPart: "肩", description: "腰を反らさず耳の横から真上へプレスする。" },
        "zh-CN": { name: "肩部推举", bodyPart: "肩部", description: "背部紧贴靠垫，收紧核心避免塌腰，垂直向上推起至手臂接近伸直。" },
        en: { name: "Shoulder Press", bodyPart: "Shoulders", description: "Brace core against backrest and press overhead smoothly without arching lower back." },
        ko: { name: "어깨 프레스", bodyPart: "어깨", description: "허리가 뜨지 않게 등받이에 밀착한 상태로 수직으로 밀어 올립니다." },
      },
      icon: "💪",
      targetSets: 3,
      defaultWeight: 85,
      imageStorageUrl: "",
      updatedAt: now,
    },
    {
      id: "machine-44",
      number: "44",
      category: "gym",
      name: "アブドミナル",
      bodyPart: "腹",
      description: "息を吐きながら肋骨を骨盤へ丸め込むように収縮する。",
      translations: {
        ja: { name: "アブドミナル", bodyPart: "腹", description: "息を吐きながら肋骨を骨盤へ丸め込むように収縮する。" },
        "zh-CN": { name: "卷腹机", bodyPart: "腹部", description: "呼气时卷曲脊柱让肋骨靠近骨盆，避免用手臂硬拉借力。" },
        en: { name: "Abdominal Crunch", bodyPart: "Abs", description: "Exhale while curling ribs toward pelvis; keep arms relaxed and let abs drive motion." },
        ko: { name: "앱도미널", bodyPart: "복근", description: "숨을 내쉬며 갈비뼈를 골반 쪽으로 말아주듯 복근을 수축합니다." },
      },
      icon: "🍫",
      targetSets: 3,
      defaultWeight: 110,
      imageStorageUrl: "",
      updatedAt: now,
    },
  ];
  return [...gymMachines, ...createHomeMachinePresets()];
}

export function createDemoSessions(todayDate = new Date()) {
  const fmt = (d) => {
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, "0");
    const day = String(d.getDate()).padStart(2, "0");
    return `${y}-${m}-${day}`;
  };

  // Deliberately skewed distribution (more Chest & Back, moderate Legs/Shoulders, light Abs, 0 Arms)
  // so the Anatomy Heatmap clearly showcases most-trained vs under-trained muscle zones!
  const offsets = [14, 11, 9, 6, 4, 2, 1];
  const templates = [
    {
      weightKg: 73.2, bodyFatPercent: 19.4, muscleMassKg: 51.8, bodyWaterPercent: 57.6, bmi: 23.4, basalMetabolism: 1530, visceralFat: 8.5,
      systolic: 122, diastolic: 80, pulse: 74,
      sets: [
        { machineId: "machine-8", machineNumber: "8", machineName: "チェストプレス", setIndex: 1, weightLb: 135, reps: 10 },
        { machineId: "machine-8", machineNumber: "8", machineName: "チェストプレス", setIndex: 2, weightLb: 140, reps: 10 },
        { machineId: "machine-8", machineNumber: "8", machineName: "チェストプレス", setIndex: 3, weightLb: 140, reps: 10 },
        { machineId: "machine-11a", machineNumber: "11a", machineName: "ペックフライ", setIndex: 1, weightLb: 85, reps: 12 },
        { machineId: "machine-11a", machineNumber: "11a", machineName: "ペックフライ", setIndex: 2, weightLb: 90, reps: 10 },
        { machineId: "machine-11a", machineNumber: "11a", machineName: "ペックフライ", setIndex: 3, weightLb: 90, reps: 10 },
      ],
    },
    {
      weightKg: 72.9, bodyFatPercent: 19.1, muscleMassKg: 52.0, bodyWaterPercent: 57.9, bmi: 23.3, basalMetabolism: 1538, visceralFat: 8.2,
      systolic: 118, diastolic: 78, pulse: 71,
      sets: [
        { machineId: "machine-31", machineNumber: "31", machineName: "ラットプルダウン", setIndex: 1, weightLb: 125, reps: 10 },
        { machineId: "machine-31", machineNumber: "31", machineName: "ラットプルダウン", setIndex: 2, weightLb: 130, reps: 10 },
        { machineId: "machine-31", machineNumber: "31", machineName: "ラットプルダウン", setIndex: 3, weightLb: 130, reps: 10 },
        { machineId: "machine-44", machineNumber: "44", machineName: "アブドミナル", setIndex: 1, weightLb: 110, reps: 12 },
        { machineId: "machine-44", machineNumber: "44", machineName: "アブドミナル", setIndex: 2, weightLb: 110, reps: 12 },
      ],
    },
    {
      weightKg: 72.5, bodyFatPercent: 18.8, muscleMassKg: 52.3, bodyWaterPercent: 58.2, bmi: 23.1, basalMetabolism: 1545, visceralFat: 8.0,
      systolic: 120, diastolic: 79, pulse: 72,
      sets: [
        { machineId: "machine-21", machineNumber: "21", machineName: "レッグプレス", setIndex: 1, weightLb: 170, reps: 10 },
        { machineId: "machine-21", machineNumber: "21", machineName: "レッグプレス", setIndex: 2, weightLb: 180, reps: 10 },
        { machineId: "machine-21", machineNumber: "21", machineName: "レッグプレス", setIndex: 3, weightLb: 180, reps: 12 },
        { machineId: "machine-4", machineNumber: "4", machineName: "ショルダープレス", setIndex: 1, weightLb: 80, reps: 10 },
        { machineId: "machine-4", machineNumber: "4", machineName: "ショルダープレス", setIndex: 2, weightLb: 85, reps: 10 },
      ],
    },
    {
      weightKg: 72.3, bodyFatPercent: 18.6, muscleMassKg: 52.5, bodyWaterPercent: 58.3, bmi: 23.0, basalMetabolism: 1550, visceralFat: 7.9,
      systolic: 119, diastolic: 77, pulse: 70,
      sets: [
        { machineId: "home-101", machineNumber: "101", machineName: "ダンベルフロアプレス", setIndex: 1, weightLb: 30, reps: 12 },
        { machineId: "home-101", machineNumber: "101", machineName: "ダンベルフロアプレス", setIndex: 2, weightLb: 30, reps: 12 },
        { machineId: "home-101", machineNumber: "101", machineName: "ダンベルフロアプレス", setIndex: 3, weightLb: 35, reps: 10 },
        { machineId: "home-102", machineNumber: "102", machineName: "チューブシーテッドロウ", setIndex: 1, weightLb: 25, reps: 12 },
        { machineId: "home-102", machineNumber: "102", machineName: "チューブシーテッドロウ", setIndex: 2, weightLb: 25, reps: 12 },
      ],
    },
  ];

  return offsets.map((off, idx) => {
    const d = new Date(todayDate);
    d.setDate(d.getDate() - off);
    const dateStr = fmt(d);
    const tpl = templates[idx % templates.length];
    return {
      id: `demo-session-${idx + 1}`,
      uid: "demo",
      date: dateStr,
      startedAt: `${dateStr}T17:15:00`,
      endedAt: `${dateStr}T18:08:00`,
      systolic: tpl.systolic,
      diastolic: tpl.diastolic,
      pulse: tpl.pulse,
      weightKg: Number((tpl.weightKg - idx * 0.08).toFixed(1)),
      bodyFatPercent: Number((tpl.bodyFatPercent - idx * 0.08).toFixed(1)),
      muscleMassKg: Number((tpl.muscleMassKg + idx * 0.06).toFixed(1)),
      bodyWaterPercent: tpl.bodyWaterPercent,
      bmi: tpl.bmi,
      basalMetabolism: tpl.basalMetabolism + idx * 3,
      visceralFat: tpl.visceralFat,
      sets: tpl.sets.map((s, sIdx) => ({
        ...s,
        storedWeightUnit: "lb",
        completedAt: `${dateStr}T17:${String(22 + sIdx * 4).padStart(2, "0")}:00`,
      })),
      syncedAt: Date.now(),
    };
  });
}
