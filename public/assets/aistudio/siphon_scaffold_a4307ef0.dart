import 'dart:ui';
import 'package:flutter/material.dart';
import 'package:flutter/physics.dart';

void main() {
  runApp(const SiphonApp());
}

class SiphonApp extends StatefulWidget {
  const SiphonApp({super.key});

  @override
  State<SiphonApp> createState() => _SiphonAppState();
}

class _SiphonAppState extends State<SiphonApp> {
  bool _isDark = true;

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      debugShowCheckedModeBanner: false,
      themeMode: _isDark ? ThemeMode.dark : ThemeMode.light,
      theme: ThemeData.light(useMaterial3: true),
      darkTheme: ThemeData.dark(useMaterial3: true),
      home: MainShell(
        isDark: _isDark,
        onToggleTheme: () => setState(() => _isDark = !_isDark),
      ),
    );
  }
}

class MainShell extends StatefulWidget {
  final bool isDark;
  final VoidCallback onToggleTheme;

  const MainShell({
    super.key,
    required this.isDark,
    required this.onToggleTheme,
  });

  @override
  State<MainShell> createState() => _MainShellState();
}

class _MainShellState extends State<MainShell> {
  int _selectedIndex = 0;

  final List<({String label, IconData icon, Color accent})> _tabs = [
    (label: 'Home', icon: Icons.home_rounded, accent: Colors.deepOrange),
    (label: 'Work', icon: Icons.grid_view_rounded, accent: Colors.purpleAccent),
    (label: 'Notes', icon: Icons.article_rounded, accent: Colors.blueAccent),
    (label: 'About', icon: Icons.person_rounded, accent: Colors.amber),
  ];

  @override
  Widget build(BuildContext context) {
    final isDark = widget.isDark;
    final bgColor = isDark ? const Color(0xFF141118) : const Color(0xFFF4F1EA);
    final textColor = isDark ? Colors.white : const Color(0xFF1C1610);

    return Scaffold(
      backgroundColor: bgColor,
      // Wichtig: Ermöglicht das Durchscheinen des Inhalts unter der schwebenden Leiste
      extendBody: true,
      body: Stack(
        children: [
          // Hintergrund-Atmosphäre (performant über RadialGradients)
          Positioned.fill(
            child: AnimatedContainer(
              duration: const Duration(milliseconds: 400),
              decoration: BoxDecoration(
                gradient: RadialGradient(
                  center: const Alignment(-0.5, -0.3),
                  radius: 1.1,
                  colors: [
                    _tabs[_selectedIndex].accent.withOpacity(isDark ? 0.28 : 0.22),
                    bgColor,
                  ],
                ),
              ),
            ),
          ),

          // Scrollbarer Beispiel-Inhalt (läuft sichtbar unter der Navbar durch)
          ListView.builder(
            padding: const EdgeInsets.fromLTRB(20, 70, 20, 120),
            itemCount: 15,
            itemBuilder: (context, index) {
              return Container(
                margin: const EdgeInsets.only(bottom: 14),
                padding: const EdgeInsets.all(20),
                decoration: BoxDecoration(
                  color: (isDark ? Colors.white : Colors.black).withOpacity(0.06),
                  borderRadius: BorderRadius.circular(24),
                  border: Border.all(
                    color: (isDark ? Colors.white : Colors.black).withOpacity(0.08),
                  ),
                ),
                child: Row(
                  children: [
                    CircleAvatar(
                      backgroundColor: const Color(0xFFF29A14).withOpacity(0.2),
                      child: Icon(_tabs[_selectedIndex].icon, color: const Color(0xFFF29A14)),
                    ),
                    const SizedBox(width: 16),
                    Text(
                      '${_tabs[_selectedIndex].label} – Element ${index + 1}',
                      style: TextStyle(
                        color: textColor,
                        fontSize: 16,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ],
                ),
              );
            },
          ),
        ],
      ),

      // Wiederverwendbare schwebende BottomNavigationBar + Theme-Button
      bottomNavigationBar: SiphonFloatingBottomBar(
        items: _tabs.map((e) => (label: e.label, icon: e.icon)).toList(),
        selectedIndex: _selectedIndex,
        isDark: isDark,
        onChanged: (index) => setState(() => _selectedIndex = index),
        onToggleTheme: widget.onToggleTheme,
      ),
    );
  }
}

class SiphonFloatingBottomBar extends StatelessWidget {
  final List<({String label, IconData icon})> items;
  final int selectedIndex;
  final bool isDark;
  final ValueChanged<int> onChanged;
  final VoidCallback onToggleTheme;

  const SiphonFloatingBottomBar({
    super.key,
    required this.items,
    required this.selectedIndex,
    required this.isDark,
    required this.onChanged,
    required this.onToggleTheme,
  });

  @override
  Widget build(BuildContext context) {
    final glassColor = isDark
        ? const Color(0xFF231A15).withOpacity(0.65)
        : Colors.white.withOpacity(0.75);
    final borderColor = isDark
        ? Colors.white.withOpacity(0.15)
        : Colors.black.withOpacity(0.08);

    return SafeArea(
      top: false,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
        child: Row(
          children: [
            // Haupt-Navigationsleiste
            Expanded(
              child: SiphonNavBar(
                items: items,
                selectedIndex: selectedIndex,
                isDark: isDark,
                glassColor: glassColor,
                borderColor: borderColor,
                onChanged: onChanged,
              ),
            ),
            const SizedBox(width: 10),

            // Separater Theme-Toggle Button (Mond / Sonne)
            ClipOval(
              child: BackdropFilter(
                filter: ImageFilter.blur(sigmaX: 20, sigmaY: 20),
                child: GestureDetector(
                  onTap: onToggleTheme,
                  child: AnimatedContainer(
                    duration: const Duration(milliseconds: 250),
                    width: 64,
                    height: 64,
                    decoration: BoxDecoration(
                      color: glassColor,
                      shape: BoxShape.circle,
                      border: Border.all(color: borderColor, width: 1),
                    ),
                    child: AnimatedSwitcher(
                      duration: const Duration(milliseconds: 250),
                      transitionBuilder: (child, anim) => RotationTransition(
                        turns: Tween(begin: 0.75, end: 1.0).animate(anim),
                        child: FadeTransition(opacity: anim, child: child),
                      ),
                      child: Icon(
                        isDark ? Icons.nightlight_round : Icons.wb_sunny_rounded,
                        key: ValueKey(isDark),
                        color: isDark ? const Color(0xFFFFAD2E) : const Color(0xFF1F1405),
                        size: 22,
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class SiphonNavBar extends StatefulWidget {
  final List<({String label, IconData icon})> items;
  final int selectedIndex;
  final bool isDark;
  final Color glassColor;
  final Color borderColor;
  final ValueChanged<int> onChanged;

  const SiphonNavBar({
    super.key,
    required this.items,
    required this.selectedIndex,
    required this.isDark,
    required this.glassColor,
    required this.borderColor,
    required this.onChanged,
  });

  @override
  State<SiphonNavBar> createState() => _SiphonNavBarState();
}

class _SiphonNavBarState extends State<SiphonNavBar>
    with SingleTickerProviderStateMixin {
  late AnimationController _controller;
  double _currentPos = 0;

  @override
  void initState() {
    super.initState();
    _currentPos = widget.selectedIndex.toDouble();
    _controller = AnimationController.unbounded(vsync: this)
      ..addListener(() => setState(() => _currentPos = _controller.value));
  }

  @override
  void didUpdateWidget(covariant SiphonNavBar oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.selectedIndex != widget.selectedIndex) {
      const spring = SpringDescription(mass: 1.0, stiffness: 320.0, damping: 24.0);
      final simulation = SpringSimulation(
        spring,
        _currentPos,
        widget.selectedIndex.toDouble(),
        _controller.velocity,
      );
      _controller.animateWith(simulation);
    }
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return ClipRRect(
      borderRadius: BorderRadius.circular(40),
      child: BackdropFilter(
        filter: ImageFilter.blur(sigmaX: 20, sigmaY: 20),
        child: AnimatedContainer(
          duration: const Duration(milliseconds: 250),
          height: 64,
          padding: const EdgeInsets.all(5),
          decoration: BoxDecoration(
            color: widget.glassColor,
            borderRadius: BorderRadius.circular(40),
            border: Border.all(color: widget.borderColor, width: 1),
          ),
          child: LayoutBuilder(
            builder: (context, constraints) {
              final count = widget.items.length;
              final itemWidth = constraints.maxWidth / count;
              final distance = (_currentPos - widget.selectedIndex).abs();
              final stretch = (distance * 16).clamp(0.0, 20.0);
              final indicatorWidth = itemWidth + stretch;
              final indicatorLeft = (_currentPos * itemWidth) - (stretch / 2);

              return Stack(
                alignment: Alignment.centerLeft,
                children: [
                  Positioned(
left: indicatorLeft.clamp(0.0, constraints.maxWidth - indicatorWidth),
width: indicatorWidth,
top: 2,
bottom: 2,
child: Container(
decoration: BoxDecoration(
borderRadius: BorderRadius.circular(32),
gradient: const LinearGradient(
begin: Alignment.topCenter,
end: Alignment.bottomCenter,
colors: [
Color(0xFFFFAD2E),
Color(0xFFF29A14),
Color(0xFFE08306),
],
),
boxShadow: [
BoxShadow(
color: const Color(0xFFF29A14).withOpacity(0.4),
blurRadius: 12,
offset: const Offset(0, 3),
),
],
),
),
),
Row(
children: List.generate(count, (index) {
final item = widget.items[index];
final isSelected = index == widget.selectedIndex;
final unselectedColor = widget.isDark
? Colors.white.withOpacity(0.65)
: Colors.black.withOpacity(0.6);
final contentColor = isSelected
? const Color(0xFF1F1405)
: unselectedColor;
return Expanded(
child: GestureDetector(
behavior: HitTestBehavior.opaque,
onTap: () => widget.onChanged(index),
child: Center(
child: Row(
mainAxisSize: MainAxisSize.min,
children: [
Icon(item.icon, size: 17, color: contentColor),
const SizedBox(width: 5),
Flexible(
child: Text(
item.label,
overflow: TextOverflow.ellipsis,
style: TextStyle(
color: contentColor,
fontWeight: isSelected
? FontWeight.w700
: FontWeight.w500,
fontSize: 12.5,
),
),
),
],
),
),
),
);
}),
),
],
);
},
),
),
),
);
}
}