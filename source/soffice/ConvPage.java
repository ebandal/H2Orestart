/* Copyright (C) 2023 ebandal
 * 
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 * 
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 * 
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>
 */
/* 본 제품은 한글과컴퓨터의 ᄒᆞᆫ글 문서 파일(.hwp) 공개 문서를 참고하여 개발하였습니다.
 * 개방형 워드프로세서 마크업 언어(OWPML) 문서 구조 KS X 6101:2018 문서를 참고하였습니다.
 * 작성자 : 반희수 ebandal@gmail.com  
 * 작성일 : 2022.10
 */
package soffice;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.sun.star.awt.FontDescriptor;
import com.sun.star.awt.SimpleFontMetric;
import com.sun.star.awt.XDevice;
import com.sun.star.awt.XFont;
import com.sun.star.awt.XToolkit;
import com.sun.star.beans.PropertyValue;
import com.sun.star.beans.PropertyVetoException;
import com.sun.star.beans.UnknownPropertyException;
import com.sun.star.beans.XPropertySet;
import com.sun.star.container.NoSuchElementException;
import com.sun.star.container.XNameAccess;
import com.sun.star.container.XNameContainer;
import com.sun.star.graphic.XGraphic;
import com.sun.star.graphic.XGraphicProvider;
import com.sun.star.io.IOException;
import com.sun.star.lang.DisposedException;
import com.sun.star.lang.IllegalArgumentException;
import com.sun.star.lang.WrappedTargetException;
import com.sun.star.lib.uno.adapter.ByteArrayToXInputStreamAdapter;
import com.sun.star.style.BreakType;
import com.sun.star.style.GraphicLocation;
import com.sun.star.style.NumberingType;
import com.sun.star.style.PageStyleLayout;
import com.sun.star.style.ParagraphAdjust;
import com.sun.star.style.VerticalAlignment;
import com.sun.star.style.XStyle;
import com.sun.star.style.XStyleFamiliesSupplier;
import com.sun.star.text.ControlCharacter;
import com.sun.star.text.PageNumberType;
import com.sun.star.text.TextColumn;
import com.sun.star.text.XText;
import com.sun.star.text.XTextColumns;
import com.sun.star.text.XTextCursor;
import com.sun.star.text.XParagraphCursor;
import com.sun.star.text.XTextDocument;
import com.sun.star.text.XTextField;
import com.sun.star.uno.Exception;
import com.sun.star.uno.UnoRuntime;

import HwpDoc.Exception.HwpParseException;
import HwpDoc.HwpElement.HwpRecord_CharShape;
import HwpDoc.HwpElement.HwpRecord_FaceName;
import HwpDoc.HwpElement.HwpRecord_ParaShape;
import HwpDoc.paragraph.Ctrl_AutoNumber;
import HwpDoc.paragraph.Ctrl_ColumnDef;
import HwpDoc.paragraph.Ctrl_HeadFoot;
import HwpDoc.paragraph.Ctrl_PageNumPos;
import HwpDoc.paragraph.Ctrl_SectionDef;
import HwpDoc.paragraph.Ctrl_ShapePic;
import HwpDoc.paragraph.HwpParagraph;
import HwpDoc.section.Page;

public class ConvPage {
    private static final Logger log = Logger.getLogger(ConvPage.class.getName());

    private static Map<Integer, String> pageStyleNameMap = new HashMap<Integer, String>();
    private static Map<Integer, Ctrl_SectionDef> pageMap = new HashMap<Integer, Ctrl_SectionDef>();
    private static List<Integer> headerDone = new ArrayList<>();    // Header 중복을 
    private static List<Integer> footerDone = new ArrayList<>();
    private static int customIndex = 0;
    private static int secdIndex = 0;
    private static final String PAGE_STYLE_PREFIX = "HWP ";

    public static int getSectionIndex() {
        return secdIndex;
    }

    public static void setSectionIndex(int index) {
        secdIndex = index;
    }

    public static Ctrl_SectionDef getCurrentPage() {
        return pageMap.get(secdIndex);
    }

    public static void reset(WriterContext wContext) {
        deleteAllCustomPageStyle(wContext);
        headerDone.clear();
        footerDone.clear();
        pageBoxes.clear();
        masterStyles.clear();
        secdIndex = 0;
        customIndex = 0;
    }

    private static void deleteAllCustomPageStyle(WriterContext wContext) {
        if (wContext.mMyDocument != null) {
            try {
                XStyleFamiliesSupplier xSupplier = (XStyleFamiliesSupplier) UnoRuntime
                        .queryInterface(XStyleFamiliesSupplier.class, wContext.mMyDocument);
                XNameAccess xFamilies = (XNameAccess) UnoRuntime.queryInterface(XNameAccess.class,
                        xSupplier.getStyleFamilies());
                XNameContainer xFamily = (XNameContainer) UnoRuntime.queryInterface(XNameContainer.class,
                        xFamilies.getByName("PageStyles"));

                for (Integer custIndex : pageStyleNameMap.keySet()) {
                    try {
                        if (xFamily.hasByName(pageStyleNameMap.get(custIndex))) {
                            xFamily.removeByName(pageStyleNameMap.get(custIndex));
                        }
                    } catch (DisposedException e) {
                        log.severe(e.getMessage());
                    }
                }
            } catch (NoSuchElementException | WrappedTargetException e) {
                log.severe(e.getMessage());
            }
        }
        pageStyleNameMap.clear();
        pageMap.clear();
    }

    // 시스템에 따라 같은 폰트가 한글명 또는 영문명으로만 등록되므로, 두 이름을 모두 확인한다.
    private static final String[][] FONT_NAME_ALIASES = {
        { "굴림", "Gulim" },
        { "굴림체", "GulimChe" },
        { "돋움", "Dotum" },
        { "돋움체", "DotumChe" },
        { "바탕", "Batang" },
        { "바탕체", "BatangChe" },
        { "궁서", "Gungsuh" },
        { "궁서체", "GungsuhChe" },
        { "새굴림", "New Gulim" },
        { "맑은 고딕", "Malgun Gothic" },
        { "나눔고딕", "NanumGothic" },
        { "나눔명조", "NanumMyeongjo" },
        { "나눔고딕코딩", "NanumGothicCoding" },
        { "나눔바른고딕", "NanumBarunGothic" },
        { "나눔바른펜", "NanumBarunpen" },
        { "함초롬바탕", "HCR Batang" },
        { "함초롬돋움", "HCR Dotum" },
    };

    /**
     * 설치된 폰트 이름을 찾는다. 주어진 이름이 없으면 같은 폰트의 다른 이름(한글명/영문명)을 확인한다.
     * @return 설치된 폰트 이름, 없으면 null
     */
    static String findInstalledFontName(String fontName) {
        if (fontName == null) {
            return null;
        }
        if (WriterContext.fontNameSet.contains(fontName)) {
            return fontName;
        }
        for (String[] aliases : FONT_NAME_ALIASES) {
            boolean matched = false;
            for (String alias : aliases) {
                if (alias.equalsIgnoreCase(fontName)) {
                    matched = true;
                }
            }
            if (matched) {
                for (String alias : aliases) {
                    if (WriterContext.fontNameSet.contains(alias)) {
                        return alias;
                    }
                }
            }
        }
        return null;
    }

    public static void adjustFontIfNotExists(WriterContext wContext) {
    	
        try {
            Object o = wContext.mMCF.createInstanceWithContext("com.sun.star.awt.Toolkit", wContext.mContext);
            XToolkit xToolkit = UnoRuntime.queryInterface(XToolkit.class, o);
            XDevice device = xToolkit.createScreenCompatibleDevice(0, 0);
            FontDescriptor[] fds = device.getFontDescriptors();

            // 장평 조정 대상 폰트가 시스템에서 지원하는 폰트인지 알기 위해 저장
            for (int i = 0; i < fds.length; i++) {
                WriterContext.fontNameSet.add(fds[i].Name);
            }

            // LibreOffice는 폰트마다 줄간격이 달라서 폰트별 줄간격 가중치를 미리 포함해 놓는다.
            // 폰트(크기100)의 Ascent와 Descent 합이 117 이하이면 가중치 0.87.  예) 굴림,돋움,궁서,바탕,새굴림,HY*,휴먼*
            // 폰트(크기100)의 Ascent와 Descent 합이 130 이하이면 가중치 0.857. 예) 휴먼편지체
            // 폰트(크기100)의 Ascent와 Descent 합이 133 이하이면 가중치 0.764. 예) 함초롬*,한컴*
            // 폰트(크기100)의 Ascent와 Descent 합이 133 이상이면 가중치 0.752. 예) 맑은 고딕
            List<HwpRecord_FaceName> fontnameList = WriterContext.getFontNames();
            for (HwpRecord_FaceName fontname: fontnameList) {
                FontDescriptor fd = new FontDescriptor();
                fd.Name = fontname.faceName==null? fontname.substFace: fontname.faceName;
                fd.Height = 100;
                XFont xFont = device.getFont(fd);
                SimpleFontMetric fontMetric = xFont.getFontMetric();
                log.fine("Font[" + fd.Name + "] ascent="+fontMetric.Ascent+", descent="+fontMetric.Descent+", leading="+fontMetric.Leading);

                double fontAscDes = fontMetric.Ascent+fontMetric.Descent;
                double fontLineSpaceAlpha = 0.870; // 기본 0.870
                if (fontAscDes >= 117 && fontAscDes < 130) {
                    fontLineSpaceAlpha = 0.857;
                } else if (fontAscDes >= 130 && fontAscDes < 133) {
                    fontLineSpaceAlpha = 0.764;
                } else if (fontAscDes >= 133) {
                    fontLineSpaceAlpha = 0.752;
                }
                WriterContext.setFontNameLineSpaceAlpha(fontname.faceName, fontLineSpaceAlpha);
            }
            
            for (int i = 0; i < wContext.getDocInfo().charShapeList.size(); i++) {
                HwpRecord_CharShape font = (HwpRecord_CharShape) wContext.getDocInfo().charShapeList.get(i);

                // 같은 폰트가 다른 이름(한글명/영문명)으로 설치되어 있으면 설치된 이름으로 바꾼다.
                for (int j = 0; j < font.fontName.length; j++) {
                    if (font.fontName[j]!=null && WriterContext.fontNameSet.contains(font.fontName[j])==false) {
                        String installedName = findInstalledFontName(font.fontName[j]);
                        if (installedName != null) {
                            log.fine("Font[" + font.fontName[j] + "] is installed as Font[" + installedName + "]");
                            font.fontName[j] = installedName;
                        }
                    }
                }

                if (font.fontName[0]!=null && WriterContext.fontNameSet.contains(font.fontName[0])==false) {
                    String replaceFontName = null;

                    // 한컴 전용폰트이므로, 대체폰트로 교체.
                    // 글자 폭을 측정한 폰트는 나눔고딕으로 대체하고 FontWidthCorrection 으로 폭을 맞춘다.
                    switch (FontWidthCorrection.hasHancomWidths(font.fontName[0]) ? "" : font.fontName[0]) {
                    case "한컴 윤고딕 720":
                        replaceFontName = "나눔스퀘어 Light";
                        break;
                    case "한컴 윤고딕 740":
                        replaceFontName = "나눔스퀘어";
                        break;
                    case "한컴 윤체 M":
                    case "한컴 윤고딕 230":
                    case "한컴 윤고딕 240":
                    case "한컴 윤고딕 760":
                        replaceFontName = "나눔스퀘어 Bold";
                        break;
                    case "한컴 윤체 B":
                    case "한컴 윤고딕 250":
                    case "HY견고딕":
                        replaceFontName = "나눔스퀘어 ExtraBold";
                        break;
                    case "가는안상수체":
                    case "중간안상수체":
                    case "굵은안상수체":
                    case "안상수2006가는":
                    case "안상수2006굵은":
                    case "안상수2006중간":
                        replaceFontName = "나눔바른펜";
                        break;
                    case "HY궁서":
                        replaceFontName = "궁서";
                        break;
                    case "HY그래픽":
                        replaceFontName = "나눔고딕코딩";
                        break;
                    case "휴먼옛체":
                        replaceFontName = "나눔명조 옛한글";
                        break;
                    case "HY견명조":
                        replaceFontName = "나눔명조 ExtraBold";
                        break;
                    default:
                        replaceFontName = null;
                    }
                    String installedReplaceName = findInstalledFontName(replaceFontName);
                    if (installedReplaceName == null) {
                        // 나눔고딕으로 대체. 글자 폭 차이는 FontWidthCorrection 이 글자 종류별 자간으로 보정한다.
                        installedReplaceName = findInstalledFontName(FontWidthCorrection.SUBST_FONT_NAME);
                        if (installedReplaceName != null) {
                            font.origFontName = font.fontName.clone();
                        }
                    }
                    for (int j = 0; j < font.fontName.length; j++) {
                        if (installedReplaceName != null) {
                            log.fine("Font[" + font.fontName[j] + "] does not exist. so replacing with basic Font["
                                    + installedReplaceName + "]");
                            font.fontName[j] = installedReplaceName;
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    // Hwp에 맞는 Page Style을 미리 등록해놓자.
    public static String makeCustomPageStyle(WriterContext wContext, Ctrl_SectionDef secd) throws HwpParseException {
        String styleName = null;
        try {
            XStyle xPageStyle = UnoRuntime.queryInterface(XStyle.class,
                    wContext.mMSF.createInstance("com.sun.star.style.PageStyle"));
            XStyleFamiliesSupplier xSupplier = (XStyleFamiliesSupplier) UnoRuntime
                    .queryInterface(XStyleFamiliesSupplier.class, wContext.mMyDocument);
            XNameAccess xFamilies = (XNameAccess) UnoRuntime.queryInterface(XNameAccess.class,
                    xSupplier.getStyleFamilies());
            XNameContainer xFamily = (XNameContainer) UnoRuntime.queryInterface(XNameContainer.class,
                    xFamilies.getByName("PageStyles"));
            styleName = PAGE_STYLE_PREFIX + customIndex;
            if (xFamily.hasByName(styleName) == false) {
                xFamily.insertByName(styleName, xPageStyle);
            }
            
            XPropertySet xStyleProps = (XPropertySet) UnoRuntime.queryInterface(XPropertySet.class, xPageStyle);
           
            // DEBUG
            XPropertySet propSet = UnoRuntime.queryInterface(XPropertySet.class, wContext.mTextCursor);
            propSet.setPropertyValue("PageDescName", styleName);
            // DEBUG
            
            // Size,Width,Height,Hidden,TextVerticalAdjust,
            // LeftMargin,RightMargin,TopMargin,BottomMargin,
            
            if (secd.page.landscape == false) {
                xStyleProps.setPropertyValue("Width", Integer.valueOf(Transform.translateHwp2Office(secd.page.width)));
                xStyleProps.setPropertyValue("Height",
                        Integer.valueOf(Transform.translateHwp2Office(secd.page.height)));
            } else {
                xStyleProps.setPropertyValue("Width", Integer.valueOf(Transform.translateHwp2Office(secd.page.height)));
                xStyleProps.setPropertyValue("Height", Integer.valueOf(Transform.translateHwp2Office(secd.page.width)));
            }
            xStyleProps.setPropertyValue("LeftMargin",
                    Integer.valueOf(Transform.translateHwp2Office(secd.page.marginLeft)));
            xStyleProps.setPropertyValue("RightMargin",
                    Integer.valueOf(Transform.translateHwp2Office(secd.page.marginRight)));

            // LeftBorder,RightBorder,TopBorder,BottomBorder,BorderDistance,LeftBorderDistance,RightBorderDistance,TopBorderDistance,BottomBorderDistance,
            // TextColumns,
            // UserDefinedAttributes,
            // StandardPageMode,
            // FirstIsShared,
            // IsLandscape,NumberingType,PageStyleLayout,PrinterPaperTray,
            // RegisterParagraphStyle,
            // FollowStyle,IsPhysical,DisplayName,
            // WritingMode,
            // ShadowFormat,ShadowTransparence,
            // RubyBelow,GridRubyHeight,
            // GridMode,GridLines,GridPrint,GridDisplay,GridBaseWidth,GridSnapToChars,GridBaseHeight,GridColor,
            // FillColor,FillStyle,FillColor2,FillBackground,
            // FillBitmapMode,FillBitmapName,FillBitmap,FillBitmapURL,FillBitmapSizeX,FillBitmapLogicalSize,FillBitmapOffsetX,FillBitmapOffsetY,FillBitmapPositionOffsetX,
            // FillBitmapPositionOffsetY,FillBitmapRectanglePoint,FillBitmapSizeY,FillBitmapTile,FillBitmapStretch,
            // FillGradientStepCount,FillGradient,FillGradientName,FillHatch,FillHatchName,
            // FillTransparence,FillTransparenceGradient,FillTransparenceGradientName,

            // FootnoteHeight,FootnoteLineAdjust,FootnoteLineColor,FootnoteLineTextDistance,FootnoteLineWeight,FootnoteLineStyle,FootnoteLineRelativeWidth,FootnoteLineDistance,

            // HeaderIsOn,HeaderText,HeaderTextFirst,HeaderTextLeft,HeaderTextRight,HeaderIsShared,HeaderIsDynamicHeight,HeaderHeight,
            // HeaderDynamicSpacing,HeaderBodyDistance,
            // HeaderLeftMargin,HeaderRightMargin,
            // HeaderLeftBorder,HeaderRightBorder,HeaderTopBorder,HeaderBottomBorder,HeaderBorderDistance,
            // HeaderLeftBorderDistance,HeaderRightBorderDistance,HeaderTopBorderDistance,HeaderBottomBorderDistance,
            // HeaderFillBackground,HeaderFillColor,HeaderFillColor2,HeaderFillHatchName,HeaderFillStyle,
            // HeaderFillBitmap,HeaderFillBitmapName,HeaderFillBitmapSizeY,HeaderFillBitmapPositionOffsetY,HeaderFillBitmapLogicalSize,HeaderFillBitmapStretch,HeaderFillBitmapPositionOffsetX,
            // HeaderFillTransparence,HeaderFillTransparenceGradient,HeaderFillTransparenceGradientName,
            // HeaderFillGradientStepCount,HeaderFillGradient,HeaderFillGradientName,
            // HeaderBackColor,HeaderBackGraphicURL,HeaderBackGraphic,HeaderBackGraphicFilter,HeaderBackTransparent,HeaderBackGraphicLocation,
            // HeaderShadowFormat,
            // HeaderFillBitmapTile,HeaderFillBitmapMode,HeaderFillBitmapOffsetX,HeaderFillBitmapOffsetY,HeaderFillBitmapRectanglePoint,HeaderFillBitmapSizeX,
            // HeaderFillHatch,

            if (secd.hideHeader == false) {
                if (secd.page.marginHeader >= 0) {
                    xStyleProps.setPropertyValue("TopMargin",
                            Integer.valueOf(Transform.translateHwp2Office(secd.page.marginTop)));
                    xStyleProps.setPropertyValue("HeaderIsOn", true); // 한컴(marginHeader) =
                                                                      // LO(HeaderHeight+HeaderBodyDistance)
                    xStyleProps.setPropertyValue("HeaderHeight",
                            Integer.valueOf(Transform.translateHwp2Office(secd.page.marginHeader)));
                    xStyleProps.setPropertyValue("HeaderBodyDistance", 0);
                } else {
                    xStyleProps.setPropertyValue("TopMargin", Integer
                            .valueOf(Transform.translateHwp2Office(secd.page.marginTop + secd.page.marginHeader)));
                }
            } else {
                xStyleProps.setPropertyValue("TopMargin",
                        Integer.valueOf(Transform.translateHwp2Office(secd.page.marginTop)));
                xStyleProps.setPropertyValue("HeaderIsOn", false);
            }

            // FooterIsOn,FooterText,FooterTextFirst,FooterTextLeft,FooterTextRight,FooterIsShared,FooterIsDynamicHeight,FooterHeight,
            // FooterDynamicSpacing,FooterBodyDistance,
            // FooterLeftMargin,FooterRightMargin,
            // FooterLeftBorder,FooterRightBorder,FooterTopBorder,FooterBottomBorder,FooterBorderDistance,
            // FooterLeftBorderDistance,FooterRightBorderDistance,FooterTopBorderDistance,FooterBottomBorderDistance,

            // FooterFillBackground,FooterBackGraphic,FooterBackGraphicLocation,FooterBackColor,FooterBackGraphicURL,FooterBackTransparent,FooterBackGraphicFilter,
            // FooterFillHatch,FooterFillHatchName,FooterFillStyle,
            // FooterFillColor,FooterFillColor2,
            // FooterFillBitmap,FooterFillBitmapName,FooterFillBitmapSizeY,FooterFillBitmapOffsetY,FooterFillBitmapPositionOffsetY,FooterFillBitmapSizeX,FooterFillBitmapStretch,
            // FooterFillBitmapTile,FooterFillBitmapPositionOffsetX,FooterFillBitmapMode,FooterShadowFormat,FooterFillBitmapOffsetX,FooterFillBitmapLogicalSize,FooterFillBitmapRectanglePoint,
            // FooterFillTransparence,FooterFillTransparenceGradient,FooterFillTransparenceGradientName,
            // FooterFillGradient,FooterFillGradientName,FooterFillGradientStepCount,
            if (secd.hideFooter == false) {
                if (secd.page.marginFooter >= 0) {
                    xStyleProps.setPropertyValue("BottomMargin",
                            Integer.valueOf(Transform.translateHwp2Office(secd.page.marginBottom)));
                    xStyleProps.setPropertyValue("FooterIsOn", true); // 한컴(marginHeader) =
                                                                      // LO(HeaderHeight+HeaderBodyDistance)
                    xStyleProps.setPropertyValue("FooterHeight",
                            Integer.valueOf(Transform.translateHwp2Office(secd.page.marginFooter)));
                    xStyleProps.setPropertyValue("FooterBodyDistance", 0);
                } else {
                    xStyleProps.setPropertyValue("BottomMargin", Integer
                            .valueOf(Transform.translateHwp2Office(secd.page.marginBottom + secd.page.marginFooter)));
                }
            } else {
                xStyleProps.setPropertyValue("BottomMargin",
                        Integer.valueOf(Transform.translateHwp2Office(secd.page.marginBottom)));
                xStyleProps.setPropertyValue("FooterIsOn", false);
            }

            // 쪽 테두리/배경
            applyPageBorderFill(wContext, xStyleProps, secd, styleName);

            // BackColor,BackTransparent,
            // 바탕쪽(글 · 그림 · 도형 · 표)은 문서를 다 그린 뒤(머리말이 정해진 뒤) drawMasterPages가 쪽마다 그린다.
            // 기존: 첫 그림만 쪽 가운데 배경으로 놓고 나머지 내용은 버렸다
            if (hasContent(secd.paras)) {
                masterStyles.put(styleName, secd);
            }
            // BackGraphicURL,BackGraphicFilter,BackGraphicLocation,

        } catch (Exception e) {
            log.log(Level.SEVERE, e.toString(), e);
        }

        pageStyleNameMap.put(customIndex, styleName);
        pageMap.put(customIndex, secd);
        customIndex++;
        return styleName;
    }

    private static void setBackGraphic(WriterContext wContext, XPropertySet xStyleProps, Ctrl_ShapePic pic) throws Exception, HwpParseException {
        // image ByteArray로 그림 그리기
        Object graphicProviderObject = wContext.mMCF.createInstanceWithContext("com.sun.star.graphic.GraphicProvider", wContext.mContext);
        XGraphicProvider xGraphicProvider = UnoRuntime.queryInterface(XGraphicProvider.class, graphicProviderObject);

        byte[] imageAsByteArray = null;
        String imageType = "";

        imageAsByteArray = wContext.getBinBytes(pic.binDataID);
        imageType = wContext.getBinFormat(pic.binDataID);

        if (imageAsByteArray == null || imageAsByteArray.length == 0) {
            log.severe("Something Wrong!!!. skip drawing");
            return;
        }

        PropertyValue[] v = new PropertyValue[2];
        v[0] = new PropertyValue();
        v[0].Name = "InputStream";
        v[0].Value = new ByteArrayToXInputStreamAdapter(imageAsByteArray);
        v[1] = new PropertyValue();
        v[1].Name = "MimeType";
        switch (imageType.toLowerCase()) {
        case "png":
            v[1].Value = "image/png";
            break;
        case "bmp":
            v[1].Value = "image/bmp";
            break;
        case "wmf":
            v[1].Value = "image/x-wmf";
            break;
        case "jpg":
            v[1].Value = "image/jpeg";
            break;
        case "gif":
            v[1].Value = "image/gif";
            break;
        case "tif":
            v[1].Value = "image/tiff";
            break;
        case "svg":
            v[1].Value = "image/svg+xml";
            break;
        }

        XGraphic graphic = xGraphicProvider.queryGraphic(v);

        if (graphic == null) {
            log.severe("Error loading the image");
        } else {
            // pic.xGrpOffset, pic.yGrpOffset, pic.curWidth, pic.curHeight 로 계산하여, 
            // header, footer, full, Area, tile 여부를 결정
            xStyleProps.setPropertyValue("BackGraphic", graphic);
            xStyleProps.setPropertyValue("BackTransparent", false);
            xStyleProps.setPropertyValue("BackGraphicLocation", GraphicLocation.MIDDLE_MIDDLE);
            xStyleProps.setPropertyValue("BackgroundFullSize", false);
            // 머리말에는 바탕쪽 그래픽 표시 안함
            xStyleProps.setPropertyValue("HeaderBackGraphic", graphic);
            xStyleProps.setPropertyValue("HeaderBackTransparent", false);
            xStyleProps.setPropertyValue("HeaderBackGraphicLocation", GraphicLocation.NONE);
            // 꼬리말에는 바탕쪽 그래픽 표시 안함
            xStyleProps.setPropertyValue("FooterBackGraphic", graphic);
            xStyleProps.setPropertyValue("FooterBackTransparent", false);
            xStyleProps.setPropertyValue("FooterBackGraphicLocation", GraphicLocation.NONE);

        }
	}

	public static String makeCustomPageStyle(Ctrl_SectionDef secd) {
        String styleName = PAGE_STYLE_PREFIX + customIndex;
        pageStyleNameMap.put(customIndex, styleName);
        pageMap.put(customIndex, secd);
        customIndex++;
        return styleName;
    }

    public static void setColumn(WriterContext wContext, Ctrl_ColumnDef cold) {
        try {
            XPropertySet xCursorProps = (XPropertySet) UnoRuntime.queryInterface(XPropertySet.class,
                    wContext.mTextCursor);
            String currentPageStyleName = xCursorProps.getPropertyValue("PageStyleName").toString();
            if (currentPageStyleName.equals("")) {
                currentPageStyleName = "HWP " + ConvPage.getSectionIndex();
            }
            XStyleFamiliesSupplier xSupplier = (XStyleFamiliesSupplier) UnoRuntime
                    .queryInterface(XStyleFamiliesSupplier.class, wContext.mMyDocument);
            XNameAccess xFamilies = (XNameAccess) UnoRuntime.queryInterface(XNameAccess.class,
                    xSupplier.getStyleFamilies());
            XNameContainer xFamily = (XNameContainer) UnoRuntime.queryInterface(XNameContainer.class,
                    xFamilies.getByName("PageStyles"));
            String[] elementNames = xFamily.getElementNames();
            XStyle xCurrentPageStyle = UnoRuntime.queryInterface(XStyle.class, xFamily.getByName(currentPageStyleName));
            XPropertySet xCurrentPageStyleProps = (XPropertySet) UnoRuntime.queryInterface(XPropertySet.class,
                    xCurrentPageStyle);
            XTextColumns xColumns = UnoRuntime.queryInterface(XTextColumns.class,
                    wContext.mMSF.createInstance("com.sun.star.text.TextColumns"));

            xColumns.setColumnCount(cold.colCount);
            if (cold.colSzWidths != null && cold.colSzWidths.length > 0) {
                TextColumn[] aSequence = xColumns.getColumns();
                for (int i = 0; i < cold.colSzWidths.length; i++) {
                    if (i == 0) {
                        aSequence[i].LeftMargin = 0;
                        aSequence[i].Width = (cold.colSzWidths[i] - cold.colSzGaps[i]) / 2; // 대략계산
                        aSequence[i].RightMargin = cold.colSzGaps[i] / 4; // 대략계산
                    } else if (i == cold.colSzWidths.length - 1) {
                        aSequence[i].LeftMargin = cold.colSzGaps[i - 1] / 4; // 대략계산
                        aSequence[i].Width = (cold.colSzWidths[i] - cold.colSzGaps[i - 1]) / 2; // 대략계산
                        aSequence[i].RightMargin = 0;
                    } else {
                        aSequence[i].LeftMargin = cold.colSzGaps[i - 1] / 4; // 대략계산
                        aSequence[i].Width = (cold.colSzWidths[i] - cold.colSzGaps[i]) / 2; // 대략계산
                        aSequence[i].RightMargin = cold.colSzGaps[i] / 4; // 대략계산
                    }
                }
                xColumns.setColumns(aSequence);
            }
            XPropertySet xTextColumnProps = (XPropertySet) UnoRuntime.queryInterface(XPropertySet.class, xColumns);
            boolean isAutomatic = (boolean) xTextColumnProps.getPropertyValue("IsAutomatic");
            if (isAutomatic) {
                xTextColumnProps.setPropertyValue("AutomaticDistance", Transform.translateHwp2Office(cold.sameGap)); // IsAutomatic
                                                                                                                     // ==
                                                                                                                     // true
                                                                                                                     // 일때만
                                                                                                                     // valid
            }
            xTextColumnProps.setPropertyValue("SeparatorLineColor", cold.colLineColor); // aRGB
            xTextColumnProps.setPropertyValue("SeparatorLineIsOn", true);
            xTextColumnProps.setPropertyValue("SeparatorLineRelativeHeight", 100);

            // cold.separatorType
            // xTextColumnProps.setPropertyValue("SeparatorLineStyle", 0);
            xTextColumnProps.setPropertyValue("SeparatorLineVerticalAlignment", VerticalAlignment.TOP);
            xTextColumnProps.setPropertyValue("SeparatorLineWidth", Transform.toLineWidth(cold.colLineWidth) / 2);
            xCurrentPageStyleProps.setPropertyValue("TextColumns", xColumns);

        } catch (Exception e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    public static void setHeaderFooter(WriterContext wContext, Ctrl_HeadFoot hf) throws HwpParseException {
        String styleName = null;

        try {
            XStyleFamiliesSupplier xSupplier = (XStyleFamiliesSupplier) UnoRuntime
                    .queryInterface(XStyleFamiliesSupplier.class, wContext.mMyDocument);
            XNameAccess xFamilies = (XNameAccess) UnoRuntime.queryInterface(XNameAccess.class,
                    xSupplier.getStyleFamilies());
            XNameContainer xFamily = (XNameContainer) UnoRuntime.queryInterface(XNameContainer.class,
                    xFamilies.getByName("PageStyles"));

            styleName = PAGE_STYLE_PREFIX + ConvPage.getSectionIndex();
            XPropertySet xStyleProps = (XPropertySet) UnoRuntime.queryInterface(XPropertySet.class,
                    xFamily.getByName(styleName));

            HwpDoc.section.Page page = getCurrentPage().page;
            WriterContext context2 = new WriterContext();
            context2.mContext = wContext.mContext;
            context2.mDesktop = wContext.mDesktop;
            context2.mMCF = wContext.mMCF;
            context2.mMSF = wContext.mMSF;
            context2.mMyDocument = wContext.mMyDocument;
            context2.userHomeDir = wContext.userHomeDir;

            switch (hf.whichPage) {
            case ODD:
                xStyleProps.setPropertyValue("PageStyleLayout", PageStyleLayout.MIRRORED); // 짝수쪽, 홀수쪽 번갈아 header가 나오도록
                                                                                           // 하려면 MIRROED
                xStyleProps.setPropertyValue("FirstIsShared", true); // 첫번째 페이지에도 header가 나오도록 하려면 FirstIsShaed=true
                xStyleProps.setPropertyValue((hf.isHeader == true ? "HeaderIsOn" : "FooterIsOn"), true);
                xStyleProps.setPropertyValue((hf.isHeader == true ? "HeaderIsShared" : "FooterIsShared"), false);
                xStyleProps.setPropertyValue((hf.isHeader == true ? "HeaderHeight" : "FooterHeight"), Integer.valueOf(
                        Transform.translateHwp2Office(hf.isHeader == true ? page.marginHeader : page.marginFooter)));
                xStyleProps.setPropertyValue("HeaderIsDynamicHeight", false);
                // xStyleProps.setPropertyValue("FooterBodyDistance", 0);
                XText headerTextRight = UnoRuntime.queryInterface(XText.class,
                        xStyleProps.getPropertyValue((hf.isHeader == true ? "HeaderTextRight" : "FooterTextRight")));
                XTextCursor headerCursorRight = headerTextRight.createTextCursor();
                headerCursorRight.gotoEnd(false);
                headerCursorRight.gotoStart(true);
                headerCursorRight.setString("");
                headerCursorRight.gotoEnd(false);

                context2.mText = headerTextRight;
                context2.mTextCursor = headerCursorRight;

                HwpCallback callbackOdd = new HwpCallback() {
                    @Override
                    public void onAutoNumber(Ctrl_AutoNumber autoNumber, int paraStyleID, int paraShapeID) {
                        String paraStyleName = ConvPara.getStyleName(paraStyleID);
                        HwpRecord_ParaShape paraShape = wContext.getParaShape((short) paraShapeID);
                        try {
                            XPropertySet paraProps = UnoRuntime.queryInterface(XPropertySet.class, headerCursorRight);
                            paraProps.setPropertyValue("ParaStyleName", paraStyleName);
                            ConvPara.setParagraphProperties(paraProps, paraShape, wContext.getDocInfo().compatibleDoc, ConvPara.PARA_SPACING);
                            // ConvPara.setCharacterProperties(paraProps, charShape);
                            XTextField numField;
                            XPropertySet numFieldProp;
                            switch (autoNumber.numType) {
                            case PAGE:
                            default:
                                numField = UnoRuntime.queryInterface(XTextField.class, wContext.mMSF.createInstance("com.sun.star.text.textfield.PageNumber"));
                                numFieldProp = UnoRuntime.queryInterface(XPropertySet.class, numField);
                                numFieldProp.setPropertyValue("NumberingType", NumberingType.ARABIC);
                                numFieldProp.setPropertyValue("SubType", PageNumberType.CURRENT);
                                break;
                            case TOTAL_PAGE:
                                numField = UnoRuntime.queryInterface(XTextField.class, wContext.mMSF.createInstance("com.sun.star.text.textfield.PageCount"));
                                numFieldProp = UnoRuntime.queryInterface(XPropertySet.class, numField);
                                numFieldProp.setPropertyValue("NumberingType", NumberingType.ARABIC);
                                break;
                            }
                            headerTextRight.insertTextContent(headerCursorRight, numField, false);
                            headerCursorRight.gotoEnd(false);
                        } catch (Exception e) {
                            log.log(Level.SEVERE, e.toString(), e);
                        }
                    };

                    @Override
                    public boolean onTab(String info) {
                        return false;
                    };

                    @Override
                    public boolean onText(String content, int charShapeId, int charPos, boolean append) {
                        return false;
                    }

                    @Override
                    public boolean onParaBreak() {
                        return false;
                    }
                };
                for (HwpParagraph para : hf.paras) {
                    HwpRecurs.printParaRecurs(context2, wContext, para, callbackOdd, 2);
                }
                // REMOVE last PARA_BREAK
                HwpRecurs.removeLastParaBreak(context2.mTextCursor);
                break;
            case EVEN:
                xStyleProps.setPropertyValue("PageStyleLayout", PageStyleLayout.MIRRORED); // 짝수쪽, 홀수쪽 번갈아 header가 나오도록
                                                                                           // 하려면 MIRROED
                xStyleProps.setPropertyValue("FirstIsShared", true); // 첫번째 페이지에도 header가 나오도록 하려면 FirstIsShaed=true
                xStyleProps.setPropertyValue((hf.isHeader == true ? "HeaderIsOn" : "FooterIsOn"), true);
                xStyleProps.setPropertyValue((hf.isHeader == true ? "HeaderIsShared" : "FooterIsShared"), false);
                xStyleProps.setPropertyValue((hf.isHeader == true ? "HeaderHeight" : "FooterHeight"), Integer.valueOf(
                        Transform.translateHwp2Office(hf.isHeader == true ? page.marginHeader : page.marginFooter)));
                xStyleProps.setPropertyValue("HeaderIsDynamicHeight", false);
                XText headerTextLeft = UnoRuntime.queryInterface(XText.class,
                        xStyleProps.getPropertyValue((hf.isHeader == true ? "HeaderTextLeft" : "FooterTextLeft")));
                XTextCursor headerCursorLeft = headerTextLeft.createTextCursor();
                headerCursorLeft.gotoEnd(false);
                headerCursorLeft.gotoStart(true);
                headerCursorLeft.setString("");
                headerCursorLeft.gotoEnd(false);

                context2.mText = headerTextLeft;
                context2.mTextCursor = headerCursorLeft;

                HwpCallback callbackEven = new HwpCallback() {
                    @Override
                    public void onAutoNumber(Ctrl_AutoNumber autoNumber, int paraStyleID, int paraShapeID) {
                        String paraStyleName = ConvPara.getStyleName(paraStyleID);
                        HwpRecord_ParaShape paraShape = wContext.getParaShape((short) paraShapeID);
                        try {
                            XPropertySet paraProps = UnoRuntime.queryInterface(XPropertySet.class, headerCursorLeft);
                            paraProps.setPropertyValue("ParaStyleName", paraStyleName);
                            ConvPara.setParagraphProperties(paraProps, paraShape, wContext.getDocInfo().compatibleDoc, ConvPara.PARA_SPACING);
                            // ConvPara.setCharacterProperties(paraProps, charShape);
                            XTextField numField;
                            XPropertySet numFieldProp;
                            switch (autoNumber.numType) {
                            case PAGE:
                            default:
                                numField = UnoRuntime.queryInterface(XTextField.class, wContext.mMSF.createInstance("com.sun.star.text.textfield.PageNumber"));
                                numFieldProp = UnoRuntime.queryInterface(XPropertySet.class, numField);
                                numFieldProp.setPropertyValue("NumberingType", NumberingType.ARABIC);
                                numFieldProp.setPropertyValue("SubType", PageNumberType.CURRENT);
                                break;
                            case TOTAL_PAGE:
                                numField = UnoRuntime.queryInterface(XTextField.class, wContext.mMSF.createInstance("com.sun.star.text.textfield.PageCount"));
                                numFieldProp = UnoRuntime.queryInterface(XPropertySet.class, numField);
                                numFieldProp.setPropertyValue("NumberingType", NumberingType.ARABIC);
                                break;
                            }
                            headerTextLeft.insertTextContent(headerCursorLeft, numField, false);
                            headerCursorLeft.gotoEnd(false);
                        } catch (Exception e) {
                            log.log(Level.SEVERE, e.toString(), e);
                        }
                    };

                    @Override
                    public boolean onTab(String info) {
                        return false;
                    };

                    @Override
                    public boolean onText(String content, int charShapeId, int charPos, boolean append) {
                        return false;
                    }

                    @Override
                    public boolean onParaBreak() {
                        return false;
                    }
                };
                for (HwpParagraph para : hf.paras) {
                    HwpRecurs.printParaRecurs(context2, wContext, para, callbackEven, 2);
                }
                // REMOVE last PARA_BREAK
                HwpRecurs.removeLastParaBreak(context2.mTextCursor);
                break;
            case BOTH:
                PageStyleLayout layout = (PageStyleLayout) xStyleProps.getPropertyValue("PageStyleLayout");
                if (layout != PageStyleLayout.MIRRORED) {
                    xStyleProps.setPropertyValue("PageStyleLayout", PageStyleLayout.ALL); // 짝수쪽, 홀수쪽 번갈아 header가 나오도록
                                                                                          // 하려면 MIRRORED
                }
                xStyleProps.setPropertyValue((hf.isHeader == true ? "HeaderIsOn" : "FooterIsOn"), true);
                xStyleProps.setPropertyValue((hf.isHeader == true ? "HeaderIsShared" : "FooterIsShared"), true);
                xStyleProps.setPropertyValue((hf.isHeader == true ? "HeaderHeight" : "FooterHeight"), Integer.valueOf(
                        Transform.translateHwp2Office(hf.isHeader == true ? page.marginHeader : page.marginFooter)));
                xStyleProps.setPropertyValue("HeaderIsDynamicHeight", false);
                XText headerTextBoth = UnoRuntime.queryInterface(XText.class,
                        xStyleProps.getPropertyValue((hf.isHeader == true ? "HeaderText" : "FooterText")));
                XTextCursor headerCursorBoth = headerTextBoth.createTextCursor();
                if ((hf.isHeader==true && headerDone.contains(secdIndex)==false) || 
                    (hf.isHeader==false && footerDone.contains(secdIndex)==false)) {    // Header 중복 생성 방지
                    headerCursorBoth.gotoEnd(false);
                    headerCursorBoth.gotoStart(true);
                    headerCursorBoth.setString("");
                    headerCursorBoth.gotoEnd(false);

                    context2.mText = headerTextBoth;
                    context2.mTextCursor = headerCursorBoth;

                    HwpCallback callbackBoth = new HwpCallback() {
                        @Override
                        public void onAutoNumber(Ctrl_AutoNumber autoNumber, int paraStyleID, int paraShapeID) {
                            String paraStyleName = ConvPara.getStyleName(paraStyleID);
                            HwpRecord_ParaShape paraShape = wContext.getParaShape((short) paraShapeID);
                            try {
                                XPropertySet paraProps = UnoRuntime.queryInterface(XPropertySet.class, headerCursorBoth);
                                paraProps.setPropertyValue("ParaStyleName", paraStyleName);
                                ConvPara.setParagraphProperties(paraProps, paraShape, wContext.getDocInfo().compatibleDoc, ConvPara.PARA_SPACING);
                                // ConvPara.setCharacterProperties(paraProps, charShape);
                                XTextField numField;
                                XPropertySet numFieldProp;
                                switch (autoNumber.numType) {
                                case PAGE:
                                default:
                                    numField = UnoRuntime.queryInterface(XTextField.class, wContext.mMSF.createInstance("com.sun.star.text.textfield.PageNumber"));
                                    numFieldProp = UnoRuntime.queryInterface(XPropertySet.class, numField);
                                    numFieldProp.setPropertyValue("NumberingType", NumberingType.ARABIC);
                                    numFieldProp.setPropertyValue("SubType", PageNumberType.CURRENT);
                                    break;
                                case TOTAL_PAGE:
                                    numField = UnoRuntime.queryInterface(XTextField.class, wContext.mMSF.createInstance("com.sun.star.text.textfield.PageCount"));
                                    numFieldProp = UnoRuntime.queryInterface(XPropertySet.class, numField);
                                    numFieldProp.setPropertyValue("NumberingType", NumberingType.ARABIC);
                                    break;
                                }
                                headerTextBoth.insertTextContent(headerCursorBoth, numField, false);
                                headerCursorBoth.gotoEnd(false);
                            } catch (Exception e) {
                                log.log(Level.SEVERE, e.toString(), e);
                            }
                        };

                        @Override
                        public boolean onTab(String info) {
                            return false;
                        };

                        @Override
                        public boolean onText(String content, int charShapeId, int charPos, boolean append) {
                            return false;
                        }

                        @Override
                        public boolean onParaBreak() {
                            return false;
                        }
                    };
                    if (hf.paras != null) {
                        for (HwpParagraph para : hf.paras) {
                            HwpRecurs.printParaRecurs(context2, wContext, para, callbackBoth, 2);
                        }
                        // REMOVE last PARA_BREAK
                        HwpRecurs.removeLastParaBreak(context2.mTextCursor);
                    }
                    if (hf.isHeader==true) {
                        headerDone.add(secdIndex);
                    }
                    if (hf.isHeader==false) {
                        footerDone.add(secdIndex);
                    }
                }
                break;
            }

            // PN = doc.createInstance("com.sun.star.text.textfield.PageNumber")
            // PC = doc.createInstance("com.sun.star.text.textfield.PageCount")
            // PN.NumberingType=4
            // PN.SubType="CURRENT"
            // PC.NumberingType=4

        } catch (Exception e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    public static void makeNextPage(WriterContext wContext) {
        // 지금 문단에 내용이 있을 때만 문단을 나눈다. 앞 문단 끝에서 이미 새 (빈) 문단에 있으면 나누지 않는다
        // (기존: 두 번째 구역부터 쪽 나눔마다 빈 문단이 하나씩 더 생겼다. 첫 구역에서는 나누지 않았다)
        if (secdIndex > 0 && currentParagraphHasContent(wContext)) {
            wContext.mText.insertControlCharacter(wContext.mTextCursor, ControlCharacter.PARAGRAPH_BREAK, false);
        }

        XPropertySet props = UnoRuntime.queryInterface(XPropertySet.class, wContext.mTextCursor);
        try {
            props.setPropertyValue("BreakType", BreakType.PAGE_BEFORE);
        } catch (IllegalArgumentException | UnknownPropertyException | PropertyVetoException
                | WrappedTargetException e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    private static boolean currentParagraphHasContent(WriterContext wContext) {
        XParagraphCursor pc = UnoRuntime.queryInterface(XParagraphCursor.class,
                wContext.mText.createTextCursorByRange(wContext.mTextCursor.getEnd()));
        if (pc == null) {
            return true;
        }
        pc.gotoStartOfParagraph(false);
        pc.gotoEndOfParagraph(true);
        return !pc.getString().isEmpty();
    }

    public static void makeNextColumn(WriterContext wContext) {
        XPropertySet props = UnoRuntime.queryInterface(XPropertySet.class, wContext.mTextCursor);
        try {
            props.setPropertyValue("BreakType", BreakType.COLUMN_BEFORE);
        } catch (IllegalArgumentException | UnknownPropertyException | PropertyVetoException
                | WrappedTargetException e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    public static void setupPage(WriterContext wContext, Page page) {
        String customPageStyleName = pageStyleNameMap.get(secdIndex);
        transSection(customPageStyleName, wContext.mText, wContext.mTextCursor, (secdIndex > 0));
    }

    public static void setupPageTemporary(WriterContext wContext, Page page) {
        XPropertySet propSet = UnoRuntime.queryInterface(XPropertySet.class, wContext.mTextCursor);

        try {
            if (page.landscape) {
                propSet.setPropertyValue("PageDescName", "Landscape");
            } else {
                propSet.setPropertyValue("PageDescName", "Standard");
            }
            propSet.setPropertyValue("BreakType", BreakType.PAGE_BEFORE);
            propSet.setPropertyValue("PageNumberOffset", (short) 1);

            // Page style 변경.
            // https://wiki.openoffice.org/wiki/Documentation/DevGuide/Text/Page_Layout
            int leftMargin = Transform.translateHwp2Office(page.marginLeft);
            int rightMargin = Transform.translateHwp2Office(page.marginRight);
            int topMargin = Transform.translateHwp2Office(page.marginTop)
                    + Transform.translateHwp2Office(page.marginHeader);
            int bottomMargin = Transform.translateHwp2Office(page.marginBottom)
                    + Transform.translateHwp2Office(page.marginFooter);
            setPageMargin(wContext.mMyDocument, wContext.mTextCursor, leftMargin, rightMargin, topMargin, bottomMargin);
        } catch (IllegalArgumentException | UnknownPropertyException | PropertyVetoException
                | WrappedTargetException e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    /*
     * margin value should be 100 times millimeter. ex) 1200 = 12mm margin
     */
    public static void setPageMargin(XTextDocument myDoc, XTextCursor xTCursor, int left, int right, int top,
            int buttom) {
        try {
            XStyleFamiliesSupplier xSupplier = UnoRuntime.queryInterface(XStyleFamiliesSupplier.class, myDoc);
            XPropertySet xTextCursorProps = UnoRuntime.queryInterface(XPropertySet.class, xTCursor);
            String pageStyleName = xTextCursorProps.getPropertyValue("PageStyleName").toString();
            XNameAccess xFamilies = UnoRuntime.queryInterface(XNameAccess.class, xSupplier.getStyleFamilies());
            XNameContainer xFamily = UnoRuntime.queryInterface(XNameContainer.class, xFamilies.getByName("PageStyles"));
            XStyle xStyle = UnoRuntime.queryInterface(XStyle.class, xFamily.getByName(pageStyleName));
            XPropertySet xStyleProps = (XPropertySet) UnoRuntime.queryInterface(XPropertySet.class, xStyle);
            xStyleProps.setPropertyValue("LeftMargin", Short.valueOf((short) left));
            xStyleProps.setPropertyValue("RightMargin", Short.valueOf((short) right));
            xStyleProps.setPropertyValue("TopMargin", Short.valueOf((short) top));
            xStyleProps.setPropertyValue("BottomMargin", Short.valueOf((short) buttom));
        } catch (UnknownPropertyException e1) {
            log.log(Level.SEVERE, e1.toString(), e1);
        } catch (WrappedTargetException e1) {
            log.log(Level.SEVERE, e1.toString(), e1);
        } catch (NoSuchElementException e) {
            log.log(Level.SEVERE, e.toString(), e);
        } catch (IllegalArgumentException e) {
            log.log(Level.SEVERE, e.toString(), e);
        } catch (PropertyVetoException e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    public static void transSection(String customPageStyleName, XText xText, XTextCursor cursor, boolean nextPage) {
        XPropertySet props = UnoRuntime.queryInterface(XPropertySet.class, cursor);
        try {
            props.setPropertyValue("PageDescName", customPageStyleName);
            // props.setPropertyValue("PageNumberOffset", (short)1 );
        } catch (IllegalArgumentException | UnknownPropertyException | PropertyVetoException
                | WrappedTargetException e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    public static void putPageNum(WriterContext wContext, Ctrl_PageNumPos numPoz) {
        try {
            // get current style for page style family
            XStyleFamiliesSupplier xSupplier = UnoRuntime.queryInterface(XStyleFamiliesSupplier.class, wContext.mMyDocument);
            XNameAccess xFamilies
                = (XNameAccess) UnoRuntime.queryInterface(XNameAccess.class, xSupplier.getStyleFamilies());
            XNameContainer xFamily
                = (XNameContainer) UnoRuntime.queryInterface(XNameContainer.class, xFamilies.getByName("PageStyles"));
            String pageStyleName = pageStyleNameMap.get(secdIndex);
            XStyle xStyle = UnoRuntime.queryInterface(XStyle.class, xFamily.getByName(pageStyleName));
            XPropertySet xStyleProps = (XPropertySet) UnoRuntime.queryInterface(XPropertySet.class, xStyle);

            XText footerText = null;

            switch (numPoz.pos) {
            case NONE:
                return;
            case LEFT_TOP:
            case CENTER_TOP:
            case RIGHT_TOP:
            case OUTER_TOP:
            case INNER_TOP:
                boolean headerOn = (boolean) xStyleProps.getPropertyValue("HeaderIsOn");
                if (headerOn == false) {
                    xStyleProps.setPropertyValue("HeaderIsOn", Boolean.TRUE);
                }
                footerText = UnoRuntime.queryInterface(XText.class, xStyleProps.getPropertyValue("HeaderText"));
                break;
            case LEFT_BOTTOM:
            case BOTTOM_CENTER:
            case RIGHT_BOTTOM:
            case OUTER_BOTTOM:
            case INNER_BOTTOM:
                boolean footerOn = (boolean) xStyleProps.getPropertyValue("FooterIsOn");
                if (footerOn == false) {
                    xStyleProps.setPropertyValue("FooterIsOn", Boolean.TRUE);
                }
                footerText = UnoRuntime.queryInterface(XText.class, xStyleProps.getPropertyValue("FooterText"));
                break;
            }

            XTextCursor footerCursor = footerText.createTextCursor();

            /* set footer text properties via its cursor: font, font size, paragraph orientation    */
            XPropertySet xFootProps = (XPropertySet) UnoRuntime.queryInterface(XPropertySet.class, footerCursor);
            // xFootProps.setPropertyValue("CharFontName", "맑은고딕");
            xFootProps.setPropertyValue("CharHeight", 10.0f);
            switch (numPoz.pos) {
            case NONE:
            	return;
            case LEFT_TOP:
            case LEFT_BOTTOM:
                xFootProps.setPropertyValue("ParaAdjust", ParagraphAdjust.LEFT);
                break;
            case CENTER_TOP:
            case BOTTOM_CENTER:
                xFootProps.setPropertyValue("ParaAdjust", ParagraphAdjust.CENTER);
                break;
            case RIGHT_TOP:
            case RIGHT_BOTTOM:
                xFootProps.setPropertyValue("ParaAdjust", ParagraphAdjust.RIGHT);
                break;
            case OUTER_TOP:
            case OUTER_BOTTOM:
            case INNER_TOP:
            case INNER_BOTTOM:
                /* 처리하지 못하므로 가운데 */
                xFootProps.setPropertyValue("ParaAdjust", ParagraphAdjust.CENTER);
                break;
            }

            Object oPageNum = wContext.mMSF.createInstance("com.sun.star.text.TextField.PageNumber");
            XTextField numField = UnoRuntime.queryInterface(XTextField.class, oPageNum);
            XPropertySet xNumProps = (XPropertySet) UnoRuntime.queryInterface(XPropertySet.class, numField);
            switch(numPoz.numShape) {
            case DIGIT:
                xNumProps.setPropertyValue("NumberingType", NumberingType.ARABIC);
                break;
            case CIRCLE_DIGIT:
                xNumProps.setPropertyValue("NumberingType", NumberingType.CIRCLE_NUMBER);
                break;
            case ROMAN_CAPITAL:
                xNumProps.setPropertyValue("NumberingType", NumberingType.ROMAN_UPPER);
                break;
            case ROMAN_SMALL:
                xNumProps.setPropertyValue("NumberingType", NumberingType.ROMAN_LOWER);
                break;
            case LATIN_CAPITAL:
            case CIRCLED_LATIN_CAPITAL:
                xNumProps.setPropertyValue("NumberingType", NumberingType.CHARS_UPPER_LETTER);
                break;
            case LATIN_SMALL:
            case CIRCLED_LATIN_SMALL:
                xNumProps.setPropertyValue("NumberingType", NumberingType.CHARS_LOWER_LETTER);
                break;
            case HANGLE_SYLLABLE:
                xNumProps.setPropertyValue("NumberingType", NumberingType.HANGUL_SYLLABLE_KO);
                break;
            case CIRCLED_HANGUL_SYLLABLE:
                xNumProps.setPropertyValue("NumberingType", NumberingType.HANGUL_CIRCLED_SYLLABLE_KO);
                break;
            case HANGUL_JAMO:
                xNumProps.setPropertyValue("NumberingType", NumberingType.HANGUL_JAMO_KO);
                break;
            case CIRCLED_HANGUL_JAMO:
                xNumProps.setPropertyValue("NumberingType", NumberingType.HANGUL_CIRCLED_JAMO_KO);
                break;
            case HANGUL_PHONETIC:
            case IDEOGRAPH:
            case CIRCLED_IDEOGRAPH:
            case DECAGON_CIRCLE:
            case DECAGON_CRICLE_HANGJA:
            case SYMBOL:
            case USER_CHAR:
            default:
                xNumProps.setPropertyValue("NumberingType", NumberingType.ARABIC);
                break;
            }
            xNumProps.setPropertyValue("SubType", PageNumberType.CURRENT);

            // add text fields to the footer
            XText xText = footerCursor.getText();
            // 여러번 [쪽번호위치] 있더라도 이전 쪽번호를 대체 (expand=true)
            footerCursor.gotoStart(false);
            footerCursor.gotoEnd(true);
            xText.insertTextContent(footerCursor, numField, true);

            // 줄표 넣기: "- 1 -"
            String dash = numPoz.constantDash;
            if (dash!=null && dash.length()>0 && dash.charAt(0) > ' ') {
                dash = dash.substring(0, 1);
                footerCursor.gotoStart(false);
                xText.insertString(footerCursor, dash + " ", false);
                footerCursor.gotoEnd(false);
                xText.insertString(footerCursor, " " + dash, false);
            }
        } catch (Exception | IllegalArgumentException e) {
            log.log(Level.SEVERE, e.toString(), e);
        }

    }  // end of setPageNumbers()


    // ---- 쪽 테두리/배경(PageBorderFill)을 쪽 모양의 테두리 · 채우기로 ----
    // 기존: 읽기만 하고 쓰지 않아 쪽 테두리와 쪽 배경(색 · 그림)이 빠졌다. 흰 글자를 어두운 쪽 배경 위에 쓴 서식은 글이 사라졌다
    private static boolean hasPageLine(HwpDoc.HwpElement.HwpRecord_BorderFill.Border border) {
        return border != null && border.style != null && border.style != HwpDoc.HwpElement.HwpRecordTypes.LineStyle2.NONE;
    }

    private static int lineWidth(com.sun.star.table.BorderLine2 b) {
        int w = b.OuterLineWidth + b.InnerLineWidth + b.LineDistance;
        return w > 0 ? w : b.LineWidth;
    }

    /**
     * 쪽 테두리를 한컴과 같은 자리에 둔다. 위치 기준 값은 이름과 반대로 동작한다(한컴 출력 실측 — 견본 미리보기 · python-hwpx PR #328):
     * PAPER(HWP 속성 0번 비트 1)는 본문(머리말 · 꼬리말을 포함하면 그것까지)에서 간격만큼 바깥, CONTENT(0)는 종이 가장자리에서 간격만큼 안쪽.
     * 쪽 모양의 여백 · 머리말 · 본문 자리는 그대로 두고, 테두리 선과 선-글 사이 간격만 바꾼다.
     */
    /** 머리말에 그릴 쪽 테두리: 쪽 모양 이름 → 네 변의 선 · 안쪽 끝 위치(종이 가장자리에서, 1/100mm) */
    private static final java.util.Map<String, Object[]> pageBoxes = new java.util.LinkedHashMap<>();

    static void applyPageBorderFill(WriterContext wContext, XPropertySet xStyleProps, Ctrl_SectionDef secd, String styleName) {
        try {
            if (secd.borderFills == null || secd.borderFills.isEmpty()) return;
            // 첫 항목이 양쪽(BOTH). 짝수 · 홀수 쪽을 따로 둔 문서도 쪽 모양이 하나라 양쪽 것을 쓴다
            HwpDoc.section.PageBorderFill pbf = secd.borderFills.get(0);
            HwpDoc.HwpElement.HwpRecord_BorderFill bf = WriterContext.getBorderFill(pbf.borderFill);
            if (bf == null) return;
            boolean fromBody = pbf.textBorder;
            HwpDoc.HwpElement.HwpRecord_BorderFill.Border[] borders = { bf.left, bf.right, bf.top, bf.bottom };
            String[] sides = { "Left", "Right", "Top", "Bottom" };
            // 간격은 부호 있는 16비트. 음수는 0으로
            int[] offsets = { pbf.offsetLeft, pbf.offsetRight, pbf.offsetTop, pbf.offsetBottom };
            boolean lines = false;
            for (HwpDoc.HwpElement.HwpRecord_BorderFill.Border b : borders) lines |= hasPageLine(b);
            if (lines) {
                int[] margin = new int[4], inner = new int[4], width = new int[4];
                com.sun.star.table.BorderLine2[] line = new com.sun.star.table.BorderLine2[4];
                boolean inBand = false;
                for (int k = 0; k < 4; k++) {
                    margin[k] = ((Number) xStyleProps.getPropertyValue(sides[k] + "Margin")).intValue();
                    int off = Transform.translateHwp2Office(Math.max(0, offsets[k]));
                    line[k] = Transform.toBorderLine2(borders[k]);
                    width[k] = hasPageLine(borders[k]) ? lineWidth(line[k]) : 0;
                    // 머리말(위) · 꼬리말(아래) 영역의 높이: 본문은 여백 + 이 높이에서 시작한다
                    int band = 0;
                    boolean bandInside = false;
                    if (k == 2 && Boolean.TRUE.equals(xStyleProps.getPropertyValue("HeaderIsOn"))) {
                        band = ((Number) xStyleProps.getPropertyValue("HeaderHeight")).intValue();
                        bandInside = pbf.headerInside;
                    } else if (k == 3 && Boolean.TRUE.equals(xStyleProps.getPropertyValue("FooterIsOn"))) {
                        band = ((Number) xStyleProps.getPropertyValue("FooterHeight")).intValue();
                        bandInside = pbf.footerInside;
                    }
                    if (fromBody) {
                        inner[k] = (bandInside ? margin[k] : margin[k] + band) - off; // 둘러쌀 영역에서 간격만큼 바깥
                    } else {
                        inner[k] = off + width[k];                                   // 종이 가장자리에서 간격만큼 안쪽
                    }
                    inner[k] = Math.max(width[k], inner[k]);
                    if (width[k] > 0 && inner[k] > margin[k]) inBand = true; // 선이 머리말 · 꼬리말 영역 안을 지난다
                }
                if (!inBand) {
                    // 쪽 모양의 테두리로: 글의 자리는 그대로 — 여백 = 새 여백 + 선 두께 + 선과 글 사이
                    for (int k = 0; k < 4; k++) {
                        int outer = Math.max(0, inner[k] - width[k]);
                        xStyleProps.setPropertyValue(sides[k] + "Margin", Integer.valueOf(outer));
                        xStyleProps.setPropertyValue(sides[k] + "Border", line[k]);
                        xStyleProps.setPropertyValue(sides[k] + "BorderDistance", Integer.valueOf(Math.max(0, margin[k] - outer - width[k])));
                    }
                } else {
                    // 쪽 모양 테두리는 머리말 · 꼬리말 바깥에만 그릴 수 있다. 머리말에 고정한 선으로 쪽마다 같은 자리에 그린다
                    pageBoxes.put(styleName, new Object[] { inner, width, line });
                }
            }
            if (bf.fill != null && (bf.fill.isColorFill() || bf.fill.isGradFill() || bf.fill.isImageFill())) {
                ConvGraphics.applyFill(wContext, xStyleProps, bf.fill);
                // 채울 영역: 종이(PAPER)면 쪽 전체, 쪽(PAGE) · 테두리(BORDER)면 테두리 안
                xStyleProps.setPropertyValue("BackgroundFullSize", Boolean.valueOf(pbf.fillArea == 0));
            }
        } catch (java.lang.Exception e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    /** 모든 내용을 넣은 뒤 부른다: 머리말(없으면 꼬리말)에 쪽 테두리 선을 쪽 기준 위치로 넣는다 */
    // 바탕쪽을 그릴 쪽 모양 이름 → 구역 정의
    private static Map<String, Ctrl_SectionDef> masterStyles = new java.util.LinkedHashMap<String, Ctrl_SectionDef>();

    /** 빈 문단(문단 끝 · 빈칸뿐)이 아닌 내용이 있는가 */
    static boolean hasContent(List<HwpParagraph> paras) {
        return paras != null && paras.stream()
                .filter(para -> para != null && para.p != null)
                .flatMap(para -> para.p.stream())
                .anyMatch(c -> c != null && !(c instanceof HwpDoc.paragraph.Ctrl_Character)
                        && !(c instanceof HwpDoc.paragraph.ParaText && ((HwpDoc.paragraph.ParaText) c).text.trim().isEmpty()));
    }

    /**
     * 바탕쪽을 쪽마다 그린다 — 쪽 모양의 머리말(없으면 꼬리말, 둘 다 없으면 본문 위치를 바꾸지 않는 얇은 머리말을 켠다)에 고정한 글 상자를
     * 본문 영역(바탕쪽 글 영역)에 놓고 바탕쪽 문단을 그 안에 그린다. 글 뒤에 놓고 본문 글은 지나가게 한다.
     * 양 쪽(BOTH) · 홀수 쪽(ODD) · 짝수 쪽(EVEN)을 그린다. 종류를 알 수 없는 여러 바탕쪽(HWP) · 마지막 쪽 · 임의 쪽 ·
     * 첫 쪽 감추기는 그리지 않는다.
     */
    public static void drawMasterPages(WriterContext wContext) {
        if (masterStyles.isEmpty()) return;
        XNameContainer xFamily;
        try {
            XStyleFamiliesSupplier xSupplier = (XStyleFamiliesSupplier) UnoRuntime
                    .queryInterface(XStyleFamiliesSupplier.class, wContext.mMyDocument);
            XNameAccess xFamilies = (XNameAccess) UnoRuntime.queryInterface(XNameAccess.class, xSupplier.getStyleFamilies());
            xFamily = (XNameContainer) UnoRuntime.queryInterface(XNameContainer.class, xFamilies.getByName("PageStyles"));
        } catch (java.lang.Exception e) {
            log.log(Level.SEVERE, e.toString(), e);
            return;
        }
        for (Map.Entry<String, Ctrl_SectionDef> e : masterStyles.entrySet()) {
            Ctrl_SectionDef secd = e.getValue();
            try {
                if (!xFamily.hasByName(e.getKey())) {
                    continue;
                }
                XPropertySet props = (XPropertySet) UnoRuntime.queryInterface(XPropertySet.class, xFamily.getByName(e.getKey()));
                List<Ctrl_SectionDef.MasterPage> mps = new ArrayList<Ctrl_SectionDef.MasterPage>();
                for (Ctrl_SectionDef.MasterPage mp : secd.masterPages) {
                    if (hasContent(mp.paras)) mps.add(mp);
                }
                if (mps.isEmpty()) {   // 바탕쪽 정보를 읽지 못했을 때 — 문단 전체를 양 쪽으로
                    Ctrl_SectionDef.MasterPage all = new Ctrl_SectionDef.MasterPage();
                    all.paras = secd.paras;
                    mps.add(all);
                }
                if (secd.hideMasterPage) {
                    continue;
                }
                boolean unknown = mps.size() > 1 && mps.stream().anyMatch(mp -> mp.type == null);
                boolean both = mps.stream().anyMatch(mp -> mp.type == null || "BOTH".equals(mp.type));
                boolean oddEven = mps.stream().anyMatch(mp -> "ODD".equals(mp.type) || "EVEN".equals(mp.type));
                if (unknown || (both && oddEven)) {
                    continue;
                }
                String band = masterBand(props);
                if (band == null) {
                    continue;
                }
                boolean shared = Boolean.TRUE.equals(props.getPropertyValue(band + "IsShared"));
                for (Ctrl_SectionDef.MasterPage mp : mps) {
                    String type = mp.type == null ? "BOTH" : mp.type;
                    List<String> names = new ArrayList<String>();
                    switch (type) {
                    case "BOTH":
                        names.add(band + "Text");
                        if (!shared) names.add(band + "TextLeft");
                        try {
                            if (!Boolean.TRUE.equals(props.getPropertyValue("FirstIsShared"))) names.add(band + "TextFirst");
                        } catch (com.sun.star.beans.UnknownPropertyException ignore) {
                        }
                        break;
                    case "ODD":
                    case "EVEN":
                        if (shared) {
                            continue;
                        }
                        names.add(band + ("ODD".equals(type) ? "TextRight" : "TextLeft"));
                        break;
                    default:    // LAST_PAGE · OPTIONAL_PAGE
                        continue;
                    }
                    List<XText> texts = new ArrayList<XText>();
                    for (String n : names) {
                        XText t = UnoRuntime.queryInterface(XText.class, props.getPropertyValue(n));
                        if (t == null) continue;
                        boolean seen = false;
                        for (XText u : texts) seen |= UnoRuntime.areSame(u, t);
                        if (!seen) texts.add(t);
                    }
                    for (XText t : texts) {
                        insertMasterFrame(wContext, t, secd, mp);
                    }
                }
            } catch (java.lang.Exception ex) {
                log.log(Level.SEVERE, ex.toString(), ex);
            }
        }
    }

    /** 바탕쪽 글 상자를 걸 띠 — 머리말, 없으면 꼬리말, 둘 다 없으면 본문 위치를 그대로 두는 1mm 머리말을 켠다 */
    private static String masterBand(XPropertySet props) throws java.lang.Exception {
        if (Boolean.TRUE.equals(props.getPropertyValue("HeaderIsOn"))) return "Header";
        if (Boolean.TRUE.equals(props.getPropertyValue("FooterIsOn"))) return "Footer";
        int top = ((Number) props.getPropertyValue("TopMargin")).intValue();
        int h = Math.min(100, top);
        if (h < 50) return null;
        props.setPropertyValue("HeaderIsOn", Boolean.TRUE);
        props.setPropertyValue("HeaderIsShared", Boolean.TRUE);
        props.setPropertyValue("HeaderIsDynamicHeight", Boolean.FALSE);
        props.setPropertyValue("HeaderBodyDistance", Integer.valueOf(0));
        props.setPropertyValue("HeaderHeight", Integer.valueOf(h));
        props.setPropertyValue("TopMargin", Integer.valueOf(top - h));
        return "Header";
    }

    private static void insertMasterFrame(WriterContext wContext, XText text, Ctrl_SectionDef secd, Ctrl_SectionDef.MasterPage mp)
            throws java.lang.Exception, HwpParseException {
        Page pg = secd.page;
        int w = mp.textWidth > 0 ? mp.textWidth : pg.width - pg.marginLeft - pg.marginRight;
        int h = mp.textHeight > 0 ? mp.textHeight : pg.height - pg.marginTop - pg.marginBottom - pg.marginHeader - pg.marginFooter;
        int x = Transform.translateHwp2Office(pg.marginLeft);
        int y = Transform.translateHwp2Office(pg.marginTop + pg.marginHeader);
        Object obj = wContext.mMSF.createInstance("com.sun.star.text.TextFrame");
        com.sun.star.text.XTextFrame frame = UnoRuntime.queryInterface(com.sun.star.text.XTextFrame.class, obj);
        XPropertySet fp = UnoRuntime.queryInterface(XPropertySet.class, obj);
        fp.setPropertyValue("AnchorType", com.sun.star.text.TextContentAnchorType.AT_PARAGRAPH);
        fp.setPropertyValue("SizeType", Short.valueOf(com.sun.star.text.SizeType.FIX));
        fp.setPropertyValue("WidthType", Short.valueOf(com.sun.star.text.SizeType.FIX));
        fp.setPropertyValue("Width", Integer.valueOf(Transform.translateHwp2Office(Math.max(w, 100))));
        fp.setPropertyValue("Height", Integer.valueOf(Transform.translateHwp2Office(Math.max(h, 100))));
        fp.setPropertyValue("HoriOrient", Short.valueOf(com.sun.star.text.HoriOrientation.NONE));
        fp.setPropertyValue("HoriOrientRelation", Short.valueOf(com.sun.star.text.RelOrientation.PAGE_FRAME));
        fp.setPropertyValue("HoriOrientPosition", Integer.valueOf(x));
        fp.setPropertyValue("VertOrient", Short.valueOf(com.sun.star.text.VertOrientation.NONE));
        fp.setPropertyValue("VertOrientRelation", Short.valueOf(com.sun.star.text.RelOrientation.PAGE_FRAME));
        fp.setPropertyValue("VertOrientPosition", Integer.valueOf(y));
        fp.setPropertyValue("IsFollowingTextFlow", Boolean.FALSE);
        com.sun.star.table.BorderLine2 none = new com.sun.star.table.BorderLine2();
        for (String side : new String[] { "Left", "Right", "Top", "Bottom" }) {
            fp.setPropertyValue(side + "Border", none);
            fp.setPropertyValue(side + "BorderDistance", Integer.valueOf(0));
            fp.setPropertyValue(side + "Margin", Integer.valueOf(0));
        }
        fp.setPropertyValue("FillStyle", com.sun.star.drawing.FillStyle.NONE);
        XTextCursor anchor = text.createTextCursor();
        anchor.gotoStart(false);
        text.insertTextContent(anchor, frame, false);
        // 끼운 뒤 다시 한 번(끼울 때 위치가 기본값으로 돌아가는 경우가 있다)
        fp.setPropertyValue("HoriOrientPosition", Integer.valueOf(x));
        fp.setPropertyValue("VertOrientPosition", Integer.valueOf(y));
        fp.setPropertyValue("TextWrap", com.sun.star.text.WrapTextMode.THROUGH);
        fp.setPropertyValue("Opaque", Boolean.FALSE);

        XText frameText = frame.getText();
        XTextCursor cursor = frameText.createTextCursor();
        WriterContext ctx = new WriterContext();
        ctx.mContext = wContext.mContext;
        ctx.mDesktop = wContext.mDesktop;
        ctx.mMCF = wContext.mMCF;
        ctx.mMSF = wContext.mMSF;
        ctx.mMyDocument = wContext.mMyDocument;
        ctx.userHomeDir = wContext.userHomeDir;
        ctx.mText = frameText;
        ctx.mTextCursor = cursor;
        HwpCallback callback = new HwpCallback() {
            @Override
            public void onAutoNumber(Ctrl_AutoNumber autoNumber, int paraStyleID, int paraShapeID) {
                try {
                    XTextField field;
                    XPropertySet fieldProps;
                    if (autoNumber.numType == Ctrl_AutoNumber.NumType.TOTAL_PAGE) {
                        field = UnoRuntime.queryInterface(XTextField.class, wContext.mMSF.createInstance("com.sun.star.text.textfield.PageCount"));
                        fieldProps = UnoRuntime.queryInterface(XPropertySet.class, field);
                    } else {
                        field = UnoRuntime.queryInterface(XTextField.class, wContext.mMSF.createInstance("com.sun.star.text.textfield.PageNumber"));
                        fieldProps = UnoRuntime.queryInterface(XPropertySet.class, field);
                        fieldProps.setPropertyValue("SubType", PageNumberType.CURRENT);
                    }
                    fieldProps.setPropertyValue("NumberingType", NumberingType.ARABIC);
                    frameText.insertTextContent(cursor, field, false);
                    cursor.gotoEnd(false);
                } catch (Exception ex) {
                    log.log(Level.SEVERE, ex.toString(), ex);
                }
            }
        };
        for (HwpParagraph para : mp.paras) {
            HwpRecurs.printParaRecurs(ctx, wContext, para, callback, 2);
        }
        HwpRecurs.removeLastParaBreak(cursor);
    }

    public static void drawPageBoxes(WriterContext wContext) {
        try {
            if (pageBoxes.isEmpty()) return;
            XStyleFamiliesSupplier xSupplier = (XStyleFamiliesSupplier) UnoRuntime
                    .queryInterface(XStyleFamiliesSupplier.class, wContext.mMyDocument);
            XNameAccess xFamilies = (XNameAccess) UnoRuntime.queryInterface(XNameAccess.class, xSupplier.getStyleFamilies());
            XNameContainer xFamily = (XNameContainer) UnoRuntime.queryInterface(XNameContainer.class, xFamilies.getByName("PageStyles"));
            for (java.util.Map.Entry<String, Object[]> e : pageBoxes.entrySet()) {
                if (!xFamily.hasByName(e.getKey())) continue;
                XPropertySet props = (XPropertySet) UnoRuntime.queryInterface(XPropertySet.class, xFamily.getByName(e.getKey()));
                String band = Boolean.TRUE.equals(props.getPropertyValue("HeaderIsOn")) ? "Header"
                        : Boolean.TRUE.equals(props.getPropertyValue("FooterIsOn")) ? "Footer" : null;
                if (band == null) continue;
                java.util.List<XText> texts = new java.util.ArrayList<>();
                java.util.List<String> names = new java.util.ArrayList<>();
                names.add(band + "Text");
                if (!Boolean.TRUE.equals(props.getPropertyValue(band + "IsShared"))) names.add(band + "TextLeft");
                try {
                    if (!Boolean.TRUE.equals(props.getPropertyValue("FirstIsShared"))) names.add(band + "TextFirst");
                } catch (com.sun.star.beans.UnknownPropertyException ignore) {
                }
                for (String n : names) {
                    XText t = UnoRuntime.queryInterface(XText.class, props.getPropertyValue(n));
                    if (t == null) continue;
                    boolean seen = false;
                    for (XText u : texts) seen |= UnoRuntime.areSame(u, t);
                    if (!seen) texts.add(t);
                }
                int pageW = ((Number) props.getPropertyValue("Width")).intValue();
                int pageH = ((Number) props.getPropertyValue("Height")).intValue();
                int[] inner = (int[]) e.getValue()[0];
                int[] width = (int[]) e.getValue()[1];
                com.sun.star.table.BorderLine2[] line = (com.sun.star.table.BorderLine2[]) e.getValue()[2];
                // 바깥 끝(종이 가장자리 기준)
                int left = inner[0] - width[0], right = pageW - (inner[1] - width[1]);
                int top = inner[2] - width[2], bottom = pageH - (inner[3] - width[3]);
                for (XText t : texts) {
                    for (int k = 0; k < 4; k++) {
                        if (width[k] <= 0) continue;
                        for (double[] stroke : strokes(line[k], width[k])) {
                            // stroke = {바깥 끝에서 선 가운데까지, 선 두께}
                            int c = (int) Math.round(stroke[0]);
                            int lw = (int) Math.max(1, Math.round(stroke[1]));
                            switch (k) {
                            case 0: insertBoxLine(wContext, t, left + c, top, 0, bottom - top, lw, line[k]); break;
                            case 1: insertBoxLine(wContext, t, right - c, top, 0, bottom - top, lw, line[k]); break;
                            case 2: insertBoxLine(wContext, t, left, top + c, right - left, 0, lw, line[k]); break;
                            default: insertBoxLine(wContext, t, left, bottom - c, right - left, 0, lw, line[k]); break;
                            }
                        }
                    }
                }
            }
        } catch (java.lang.Exception e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    /** 선 모양별 획: 홑선 1개, 겹선(이중 · 굵고 가는) 2개. 굵기 비율은 쪽 테두리 변환과 같게 */
    private static java.util.List<double[]> strokes(com.sun.star.table.BorderLine2 b, int w) {
        java.util.List<double[]> r = new java.util.ArrayList<>();
        if (b.InnerLineWidth > 0 && b.OuterLineWidth > 0) {
            double outer = b.OuterLineWidth, gap = b.LineDistance, in = b.InnerLineWidth;
            double sum = outer + gap + in;
            double scale = sum > 0 ? w / sum : 1;
            r.add(new double[] { outer * scale / 2, outer * scale });
            r.add(new double[] { (outer + gap) * scale + in * scale / 2, in * scale });
        } else {
            r.add(new double[] { w / 2.0, w });
        }
        return r;
    }

    private static void insertBoxLine(WriterContext wContext, XText text, int x, int y, int w, int h, int lineWidth,
            com.sun.star.table.BorderLine2 b) throws java.lang.Exception {
        Object obj = wContext.mMSF.createInstance("com.sun.star.drawing.LineShape");
        com.sun.star.drawing.XShape shape = UnoRuntime.queryInterface(com.sun.star.drawing.XShape.class, obj);
        XPropertySet p = UnoRuntime.queryInterface(XPropertySet.class, obj);
        shape.setSize(new com.sun.star.awt.Size(w, h));
        p.setPropertyValue("AnchorType", com.sun.star.text.TextContentAnchorType.AT_PARAGRAPH);
        p.setPropertyValue("HoriOrient", Short.valueOf(com.sun.star.text.HoriOrientation.NONE));
        p.setPropertyValue("HoriOrientRelation", Short.valueOf(com.sun.star.text.RelOrientation.PAGE_FRAME));
        p.setPropertyValue("HoriOrientPosition", Integer.valueOf(x));
        p.setPropertyValue("VertOrient", Short.valueOf(com.sun.star.text.VertOrientation.NONE));
        p.setPropertyValue("VertOrientRelation", Short.valueOf(com.sun.star.text.RelOrientation.PAGE_FRAME));
        p.setPropertyValue("VertOrientPosition", Integer.valueOf(y));
        p.setPropertyValue("IsFollowingTextFlow", Boolean.FALSE);
        XTextCursor cursor = text.createTextCursor();
        cursor.gotoStart(false);
        text.insertTextContent(cursor, UnoRuntime.queryInterface(com.sun.star.text.XTextContent.class, obj), false);
        // 끼운 뒤 다시 한 번(끼울 때 위치가 기본값으로 돌아가는 경우가 있다)
        p.setPropertyValue("HoriOrientPosition", Integer.valueOf(x));
        p.setPropertyValue("VertOrientPosition", Integer.valueOf(y));
        p.setPropertyValue("TextWrap", com.sun.star.text.WrapTextMode.THROUGH);
        p.setPropertyValue("Opaque", Boolean.FALSE);
        p.setPropertyValue("LineColor", Integer.valueOf(b.Color));
        p.setPropertyValue("LineWidth", Integer.valueOf(lineWidth));
        com.sun.star.drawing.LineDash dash = null;
        switch (b.LineStyle) {
        case com.sun.star.table.BorderLineStyle.DOTTED:
            dash = new com.sun.star.drawing.LineDash(com.sun.star.drawing.DashStyle.RECTRELATIVE, (short) 1, 100, (short) 0, 0, 100);
            break;
        case com.sun.star.table.BorderLineStyle.DASHED:
        case com.sun.star.table.BorderLineStyle.FINE_DASHED:
            dash = new com.sun.star.drawing.LineDash(com.sun.star.drawing.DashStyle.RECTRELATIVE, (short) 0, 0, (short) 1, 300, 200);
            break;
        case com.sun.star.table.BorderLineStyle.DASH_DOT:
            dash = new com.sun.star.drawing.LineDash(com.sun.star.drawing.DashStyle.RECTRELATIVE, (short) 1, 100, (short) 1, 300, 150);
            break;
        case com.sun.star.table.BorderLineStyle.DASH_DOT_DOT:
            dash = new com.sun.star.drawing.LineDash(com.sun.star.drawing.DashStyle.RECTRELATIVE, (short) 2, 100, (short) 1, 300, 150);
            break;
        default:
            break;
        }
        if (dash != null) {
            p.setPropertyValue("LineStyle", com.sun.star.drawing.LineStyle.DASH);
            p.setPropertyValue("LineDash", dash);
        } else {
            p.setPropertyValue("LineStyle", com.sun.star.drawing.LineStyle.SOLID);
        }
    }
}
