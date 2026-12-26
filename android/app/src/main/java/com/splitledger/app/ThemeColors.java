package com.splitledger.app;

final class ThemeColors {
    final boolean dark;
    final int background,surface,inset,text,muted,accent,primary,onPrimary,debt,border,ripple;
    private ThemeColors(boolean dark,int background,int surface,int inset,int text,int muted,int accent,int primary,int onPrimary,int debt,int border,int ripple){this.dark=dark;this.background=background;this.surface=surface;this.inset=inset;this.text=text;this.muted=muted;this.accent=accent;this.primary=primary;this.onPrimary=onPrimary;this.debt=debt;this.border=border;this.ripple=ripple;}
    static ThemeColors light(){return new ThemeColors(false,0xFFEDF2FA,0xFFF8FAFF,0xFFE2EAF7,0xFF141C33,0xFF4A5878,0xFF2849B8,0xFF3B62E6,0xFFFFFFFF,0xFFC44318,0xAAFFFFFF,0x333B62E6);}
    static ThemeColors dark(){return new ThemeColors(true,0xFF0B1020,0xFF141C33,0xFF1E2945,0xFFF0F4FF,0xFFA4B3D1,0xFF85AAFF,0xFF5B86FF,0xFF081126,0xFFFFAC8A,0x55DDE8FF,0x3385AAFF);}
}
