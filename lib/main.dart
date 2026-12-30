import 'package:adhan/adhan.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:geolocator/geolocator.dart';
import 'package:shared_preferences/shared_preferences.dart';

const ch = MethodChannel('noor');
late SharedPreferences sp;
final theme = ValueNotifier(ThemeMode.system);
const names = ['الفجر', 'الشروق', 'الظهر', 'العصر', 'المغرب', 'العشاء'];
const icons = [Icons.wb_twilight, Icons.wb_sunny_outlined, Icons.light_mode, Icons.sunny_snowing, Icons.nights_stay_outlined, Icons.dark_mode];
const methods = {'egyptian': CalculationMethod.egyptian, 'umm_al_qura': CalculationMethod.umm_al_qura, 'muslim_world_league': CalculationMethod.muslim_world_league, 'karachi': CalculationMethod.karachi, 'dubai': CalculationMethod.dubai, 'north_america': CalculationMethod.north_america};
const methodNames = {'egyptian': 'الهيئة المصرية', 'umm_al_qura': 'أم القرى', 'muslim_world_league': 'رابطة العالم الإسلامي', 'karachi': 'كراتشي', 'dubai': 'دبي', 'north_america': 'أمريكا الشمالية'};

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  sp = await SharedPreferences.getInstance();
  theme.value = ThemeMode.values[sp.getInt('theme') ?? 0];
  runApp(ValueListenableBuilder(
    valueListenable: theme,
    builder: (_, mode, __) => MaterialApp(
      debugShowCheckedModeBanner: false,
      themeMode: mode,
      theme: ThemeData(colorSchemeSeed: Colors.teal),
      darkTheme: ThemeData(colorSchemeSeed: Colors.teal, brightness: Brightness.dark),
      builder: (_, c) => Directionality(textDirection: TextDirection.rtl, child: c!),
      home: const Home(),
    ),
  ));
}

PrayerTimes? times(DateTime d) {
  final lat = sp.getDouble('lat'), lng = sp.getDouble('lng');
  if (lat == null || lng == null) return null;
  return PrayerTimes(Coordinates(lat, lng), DateComponents.from(d), methods[sp.getString('method') ?? 'egyptian']!.getParameters());
}

List<DateTime> six(PrayerTimes p) => [p.fajr, p.sunrise, p.dhuhr, p.asr, p.maghrib, p.isha];
String fmt(DateTime t) => '${t.hour % 12 == 0 ? 12 : t.hour % 12}:${t.minute.toString().padLeft(2, '0')} ${t.hour < 12 ? 'AM' : 'PM'}';

Future<void> schedule() async {
  final out = <int>[];
  final now = DateTime.now();
  for (var d = 0; d < 30; d++) {
    final p = times(DateTime(now.year, now.month, now.day + d));
    if (p == null) return;
    for (final i in [0, 2, 3, 4, 5]) {
      if (sp.getBool('lock$i') ?? true) out.add(six(p)[i].millisecondsSinceEpoch);
    }
  }
  await sp.setString('times', out.join(','));
}

class Glass extends StatelessWidget {
  final Widget child;
  const Glass(this.child, {super.key});
  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.only(bottom: 12),
        child: Material(
          color: Theme.of(context).colorScheme.surface.withOpacity(.6),
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(22), side: BorderSide(color: Colors.white.withOpacity(.25))),
          child: Padding(padding: const EdgeInsets.all(12), child: child),
        ),
      );
}

class Page extends StatelessWidget {
  final String title;
  final List<Widget> children;
  final List<Widget>? actions;
  const Page(this.title, this.children, {super.key, this.actions});
  @override
  Widget build(BuildContext context) {
    final c = Theme.of(context).colorScheme;
    return Container(
      decoration: BoxDecoration(gradient: LinearGradient(begin: Alignment.topRight, end: Alignment.bottomLeft, colors: [c.primaryContainer, c.surface, c.tertiaryContainer])),
      child: Scaffold(
        backgroundColor: Colors.transparent,
        appBar: AppBar(title: Text(title), backgroundColor: Colors.transparent, actions: actions),
        body: ListView(padding: const EdgeInsets.all(12), children: children),
      ),
    );
  }
}

void go(BuildContext c, Widget w) => Navigator.push(c, MaterialPageRoute(builder: (_) => w));

class Home extends StatefulWidget {
  const Home({super.key});
  @override
  State<Home> createState() => _Home();
}

class _Home extends State<Home> {
  String? error;
  final tasks = ['أذكار الصباح', 'أذكار المساء', 'ورد القرآن', 'صلاة الضحى', 'صلاة الوتر', 'أذكار النوم'];
  String get key {
    final n = DateTime.now();
    return 'tasks_${n.year}_${n.month}_${n.day}';
  }

  @override
  void initState() {
    super.initState();
    locate();
  }

  Future<void> locate() async {
    await schedule();
    try {
      if (!await Geolocator.isLocationServiceEnabled()) throw 'فعّل خدمة الموقع';
      var p = await Geolocator.checkPermission();
      if (p == LocationPermission.denied) p = await Geolocator.requestPermission();
      if (p == LocationPermission.denied || p == LocationPermission.deniedForever) throw 'اسمح بالوصول للموقع';
      final pos = await Geolocator.getCurrentPosition(locationSettings: const LocationSettings(accuracy: LocationAccuracy.low, timeLimit: Duration(seconds: 20)));
      await sp.setDouble('lat', pos.latitude);
      await sp.setDouble('lng', pos.longitude);
      await schedule();
      error = null;
    } catch (e) {
      error = e is String ? e : 'تعذر تحديد الموقع';
    }
    if (mounted) setState(() {});
  }

  @override
  Widget build(BuildContext context) {
    final now = DateTime.now();
    final p = times(now);
    final done = sp.getStringList(key) ?? [];
    final children = <Widget>[];
    if (error != null) children.add(Glass(ListTile(title: Text(error!), trailing: IconButton(icon: const Icon(Icons.refresh), onPressed: locate))));
    if (p != null) {
      final night = times(DateTime(now.year, now.month, now.day + 1))!.fajr.difference(p.maghrib);
      children.addAll([
        Glass(Row(children: [
          for (var i = 0; i < 6; i++)
            Expanded(child: Column(children: [Text(names[i], style: const TextStyle(fontSize: 12)), Icon(icons[i]), FittedBox(child: Text(fmt(six(p)[i])))]))
        ])),
        Glass(Text('منتصف الليل ${fmt(p.maghrib.add(night ~/ 2))}  •  الثلث الأخير ${fmt(p.maghrib.add(night * (2 / 3)))}', textAlign: TextAlign.center)),
      ]);
    }
    children.add(Glass(Column(children: [
      ListTile(title: const Text('عمل اليوم والليلة'), trailing: IconButton(icon: const Icon(Icons.share), onPressed: () => ch.invokeMethod('share', 'أنجزت اليوم ${done.length} من ${tasks.length}: ${done.join('، ')}'))),
      for (final t in tasks)
        CheckboxListTile(dense: true, title: Text(t), value: done.contains(t), onChanged: (v) async {
          v! ? done.add(t) : done.remove(t);
          await sp.setStringList(key, done);
          setState(() {});
        }),
    ])));
    Widget tile(String t, IconData i, VoidCallback f) => Expanded(child: InkWell(onTap: f, child: Glass(Column(children: [Icon(i, size: 30), Text(t)]))));
    children.add(Row(children: [
      tile('السبحة', Icons.touch_app, () => go(context, const Azkar(true))),
      const SizedBox(width: 8),
      tile('الأذكار', Icons.menu_book, () => go(context, const Azkar(false))),
      const SizedBox(width: 8),
      tile('القبلة', Icons.explore, () {
        final lat = sp.getDouble('lat');
        final msg = lat == null ? 'حدد موقعك أولًا' : 'القبلة على زاوية ${Qibla(Coordinates(lat, sp.getDouble('lng')!)).direction.round()}° من الشمال باتجاه عقارب الساعة';
        showDialog(context: context, builder: (_) => AlertDialog(content: Text(msg)));
      }),
    ]));
    return Page('نور', children, actions: [
      IconButton(icon: const Icon(Icons.settings), onPressed: () async {
        await Navigator.push(context, MaterialPageRoute(builder: (_) => const Settings()));
        await schedule();
        setState(() {});
      })
    ]);
  }
}

class Azkar extends StatefulWidget {
  final bool tasbih;
  const Azkar(this.tasbih, {super.key});
  @override
  State<Azkar> createState() => _Azkar();
}

class _Azkar extends State<Azkar> {
  final list = {'سبحان الله وبحمده': 100, 'أستغفر الله وأتوب إليه': 100, 'لا إله إلا الله وحده لا شريك له، له الملك وله الحمد وهو على كل شيء قدير': 10, 'اللهم صل وسلم على نبينا محمد': 10};
  final count = <String, int>{};
  @override
  Widget build(BuildContext context) {
    final n = sp.getInt('tasbih') ?? 0;
    if (widget.tasbih) {
      return Page('السبحة', [
        const SizedBox(height: 60),
        Center(child: FilledButton(style: FilledButton.styleFrom(shape: const CircleBorder(), fixedSize: const Size(220, 220)), onPressed: () async {
          HapticFeedback.lightImpact();
          await sp.setInt('tasbih', n + 1);
          setState(() {});
        }, child: Text('$n', style: const TextStyle(fontSize: 56)))),
        TextButton(onPressed: () async {
          await sp.setInt('tasbih', 0);
          setState(() {});
        }, child: const Text('تصفير')),
      ]);
    }
    return Page('الأذكار', [
      for (final e in list.entries)
        Glass(ListTile(title: Text(e.key), trailing: Text('${count[e.key] ?? 0}/${e.value}'), onTap: () => setState(() {
          if ((count[e.key] ?? 0) < e.value) count[e.key] = (count[e.key] ?? 0) + 1;
        })))
    ]);
  }
}

class Settings extends StatefulWidget {
  const Settings({super.key});
  @override
  State<Settings> createState() => _Settings();
}

class _Settings extends State<Settings> {
  List apps = [];
  late final white = (sp.getString('white') ?? '').split(',').where((s) => s.isNotEmpty).toSet();
  @override
  void initState() {
    super.initState();
    ch.invokeMethod<List>('apps').then((a) {
      if (mounted) setState(() => apps = a ?? []);
    });
  }

  @override
  Widget build(BuildContext context) => Page('الإعدادات', [
        Glass(Column(children: [
          const Text('الثيم'),
          SegmentedButton<ThemeMode>(
            segments: const [ButtonSegment(value: ThemeMode.system, label: Text('النظام')), ButtonSegment(value: ThemeMode.light, label: Text('Light')), ButtonSegment(value: ThemeMode.dark, label: Text('Dark'))],
            selected: {theme.value},
            onSelectionChanged: (s) {
              theme.value = s.first;
              sp.setInt('theme', s.first.index);
              setState(() {});
            },
          ),
        ])),
        Glass(DropdownButton<String>(
          isExpanded: true,
          value: sp.getString('method') ?? 'egyptian',
          items: [for (final m in methodNames.entries) DropdownMenuItem(value: m.key, child: Text(m.value))],
          onChanged: (v) async {
            await sp.setString('method', v!);
            setState(() {});
          },
        )),
        Glass(Column(children: [
          const Text('تفعيل القفل: اضغط الزر ثم «التطبيقات المثبتة» ثم «نور». إن ظهر «إعداد مقيّد» فافتح معلومات التطبيق ← ⋮ ← السماح بالإعدادات المقيّدة. الاتصال والإعدادات والشاشة الرئيسية لا تُقفل أبدًا.'),
          FilledButton(onPressed: () => ch.invokeMethod('access'), child: const Text('فتح إعدادات إمكانية الوصول')),
          for (final i in [0, 2, 3, 4, 5])
            SwitchListTile(dense: true, title: Text('القفل عند ${names[i]}'), value: sp.getBool('lock$i') ?? true, onChanged: (v) async {
              await sp.setBool('lock$i', v);
              setState(() {});
            }),
          Text('مدة القفل: ${sp.getInt('minutes') ?? 20} دقيقة'),
          Slider(min: 5, max: 60, divisions: 11, value: (sp.getInt('minutes') ?? 20).toDouble(), onChanged: (v) async {
            await sp.setInt('minutes', v.round());
            setState(() {});
          }),
        ])),
        Glass(ExpansionTile(title: const Text('تطبيقات لا تُقفل'), children: [
          for (final a in apps)
            CheckboxListTile(dense: true, title: Text(a['name']), value: white.contains(a['id']), onChanged: (v) async {
              v! ? white.add(a['id']) : white.remove(a['id']);
              await sp.setString('white', white.join(','));
              setState(() {});
            })
        ])),
      ]);
}
