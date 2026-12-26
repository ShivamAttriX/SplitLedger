package com.splitledger.app;

final class ThemeColors {
    final boolean dark;
    final int background,surface,inset,text,muted,accent,primary,onPrimary,debt,border,ripple;
    private ThemeColors(boolean dark,int background,int surface,int inset,int text,int muted,int accent,int primary,int onPrimary,int debt,int border,int ripple){this.dark=dark;this.background=background;this.surface=surface;this.inset=inset;this.text=text;this.muted=muted;this.accent=accent;this.primary=primary;this.onPrimary=onPrimary;this.debt=debt;this.border=border;this.ripple=ripple;}
    static ThemeColors light(){return new ThemeColors(false,0xFFF4F4F6,0xFFFFFFFF,0xFFEAEAEF,0xFF111114,0xFF52525B,0xFF047857,0xFF18181B,0xFFFFFFFF,0xFFC2410C,0xB0FFFFFF,0x2218181B);}
    static ThemeColors dark(){return new ThemeColors(true,0xFF050507,0xFF131316,0xFF1E1E22,0xFFF5F5F7,0xFFA8A8B3,0xFF6CE5B5,0xFFF2F2F5,0xFF09090B,0xFFFF9E80,0x44FFFFFF,0x28FFFFFF);}
}
