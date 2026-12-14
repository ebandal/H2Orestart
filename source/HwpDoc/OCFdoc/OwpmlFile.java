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
package HwpDoc.OCFdoc;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.logging.Level;
import java.util.logging.Logger;



public class OwpmlFile {
    private static final Logger log = Logger.getLogger(OwpmlFile.class.getName());

    private File file;
    private boolean useZipFile;                                     // ZIP 끝의 중앙 목록으로 읽는가
    private List<String> entryNames = new ArrayList<>();            // 항목 이름 (중앙 목록 또는 로컬 헤더 순서)
    private HashMap<String, Offset> offsetMap = new HashMap<>();    // 로컬 헤더로 읽을 때의 항목 위치

    public OwpmlFile(String filename) throws FileNotFoundException {
        this(new File(filename));
    }
    
    public OwpmlFile(File file) throws FileNotFoundException {
        this.file = file;
    }
    
    public void open() {
        // ZIP 끝의 중앙 목록으로 항목을 찾는다. 크기를 항목 뒤에 따로 적는 ZIP
        // (데이터 디스크립터, java.util.zip.ZipOutputStream 출력 등)도 읽을 수 있다
        try (ZipFile zipFile = new ZipFile(file)) {
            Enumeration<? extends ZipEntry> entries = zipFile.entries();
            while (entries.hasMoreElements()) {
                entryNames.add(entries.nextElement().getName());
            }
            useZipFile = true;
            return;
        } catch (IOException e) {
            log.warning("ZIP central directory unreadable, scanning local headers: " + e);
        }
        entryNames.clear();
        openByLocalHeaders();
    }

    /** 중앙 목록이 깨진 파일: 로컬 헤더만 보고 항목 위치를 계산한다 (데이터 디스크립터를 쓰는 ZIP 은 읽지 못한다) */
    private void openByLocalHeaders() {
        
        try (FileInputStream fileInputStream = new FileInputStream(this.file);
             ZipInputStream zipInputStream = new ZipInputStream(fileInputStream)) {
            
            ZipEntry zipEntry = null;
            long entryOffset = 0;
            
            while ((zipEntry = zipInputStream.getNextEntry()) != null) {
                // 로컬 헤더의 이름 길이는 바이트 수다 (한글 이름이면 글자 수와 다르다)
                entryOffset += 30 + zipEntry.getName().getBytes(StandardCharsets.UTF_8).length + (zipEntry.getExtra()==null ? 0 : zipEntry.getExtra().length);

                long offsetStart = entryOffset;
                entryOffset += zipEntry.getCompressedSize();
                long offsetEnd = entryOffset;
                int zipMethod = zipEntry.getMethod();
                
                offsetMap.put(zipEntry.getName(), new Offset(offsetStart, offsetEnd, zipMethod));
                entryNames.add(zipEntry.getName());
                zipInputStream.closeEntry();
            }
        } catch (IOException e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    public InputStream getInputStream(String entryName) throws IOException, DataFormatException {
        return new ByteArrayInputStream(getBytes(entryName));
    }
    
    public String findBinData(String shortName) {
        return null;
    }

    /** 항목의 압축을 푼 바이트. 항목이 없으면 DataFormatException */
    public byte[] getBytes(String entryName) throws IOException, DataFormatException {
        if (useZipFile) {
            // 그림은 변환 도중에 읽으므로 ZIP 을 열어 두지 않고 읽을 때마다 연다
            try (ZipFile zipFile = new ZipFile(file)) {
                ZipEntry entry = zipFile.getEntry(entryName);
                if (entry == null) {
                    throw new DataFormatException();
                }
                try (InputStream in = zipFile.getInputStream(entry)) {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream(entry.getSize() > 0 ? (int) entry.getSize() : 8192);
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        bos.write(buf, 0, n);
                    }
                    return bos.toByteArray();
                }
            }
        }

        Offset offset = offsetMap.get(entryName);
        if (offset == null) {
            throw new DataFormatException();
        }
        long entrySize = (int)(offset.end - offset.start);
        
        byte[] buf = new byte[(int)entrySize];
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            raf.seek(offset.start);
            int readLen = raf.read(buf, 0, (int)entrySize);
    
            if (offset.zipMethod == ZipEntry.DEFLATED) {
                buf = unzip(buf, readLen);
            }
        }

        return buf;
    }
    
    public List<String> getSections() {
        List<String> sections = entryNames.stream().filter(s -> s.contains("section"))
                                         .sorted((s1, s2) -> {
                                                int lengthCompare = Integer.compare(s1.length(), s2.length());
                                                if (lengthCompare != 0) {
                                                    return lengthCompare;
                                                }
                                                return s1.compareTo(s2);
                                            })
                                         .collect(Collectors.toList());
        return sections;
    }
    
    public String getBinData(String shortName) {
        Optional<String> binData = entryNames.stream().filter(s -> s.startsWith("BinData"))
                                                          .filter(s -> s.contains(shortName + ".")).findAny();
        return binData.orElse("");
    }
    
    public byte[] unzip(byte[] input, int inLen) throws IOException, DataFormatException {
        Inflater decompressor = new Inflater(true);
        decompressor.setInput(input, 0, input.length);
        ByteArrayOutputStream bos = new ByteArrayOutputStream(inLen);

        // Decompress the data
        byte[] buf = new byte[8096];
        while (!decompressor.finished()) {
            int count = decompressor.inflate(buf);
            if (count > 0) {
                bos.write(buf, 0, count);
            } else {
                throw new IOException("can't decompress data");
            }
        }
        bos.close();
        return bos.toByteArray();
    }
    
    public void close() throws IOException {
    }
    
    public static class Offset {
        long start;
        long end;
        int zipMethod;
        
        public Offset(long start, long end, int zipMethod) {
            this.start = start;
            this.end = end;
            this.zipMethod = zipMethod;
        }
    }

}
