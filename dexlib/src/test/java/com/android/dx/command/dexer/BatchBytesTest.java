package com.android.dx.command.dexer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.objectweb.asm.Opcodes.ACC_PUBLIC;
import static org.objectweb.asm.Opcodes.ALOAD;
import static org.objectweb.asm.Opcodes.INVOKESPECIAL;
import static org.objectweb.asm.Opcodes.RETURN;
import static org.objectweb.asm.Opcodes.V1_5;

import com.android.dex.ClassDef;
import com.android.dex.Dex;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;

import java.io.File;
import java.io.FileOutputStream;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class BatchBytesTest {
	private static final int CLASSES = 20;

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	@Test
	public void dexFileNames() {
		assertEquals("/a/converted.dex", Main.dexFileName("/a/converted.dex", 0));
		assertEquals("/a/converted2.dex", Main.dexFileName("/a/converted.dex", 1));
		assertEquals("/a/converted10.dex", Main.dexFileName("/a/converted.dex", 9));
	}

	@Test
	public void splitsOutputAndKeepsEveryClassOnce() throws Exception {
		File jar = tmp.newFile("in.jar");
		try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(jar))) {
			for (int i = 0; i < CLASSES; i++) {
				zos.putNextEntry(new ZipEntry("p/C" + i + ".class"));
				zos.write(createClass("p/C" + i));
				zos.closeEntry();
			}
		}
		File out = new File(tmp.getRoot(), "converted.dex");
		// a few hundred bytes per class: several classes per batch, several batches
		Main.main(new String[]{"--no-optimize", "--core-library", "--batch-bytes=1500",
				"--output=" + out.getPath(), jar.getPath()});

		Set<String> seen = new HashSet<>();
		int files = 0;
		int total = 0;
		for (int i = 0; ; i++) {
			File f = new File(Main.dexFileName(out.getPath(), i));
			if (!f.isFile()) break;
			files++;
			Dex dex = new Dex(f);
			for (ClassDef def : dex.classDefs()) {
				String name = dex.typeNames().get(def.getTypeIndex());
				assertTrue("duplicate " + name, seen.add(name));
				total++;
			}
		}
		assertTrue("expected several dex files, got " + files, files > 1);
		assertEquals(CLASSES, total);
		assertFalse(new File(Main.dexFileName(out.getPath(), files)).exists());
	}

	private static byte[] createClass(String name) {
		ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
		cw.visit(V1_5, ACC_PUBLIC, name, null, "java/lang/Object", null);
		MethodVisitor mv = cw.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
		mv.visitCode();
		mv.visitVarInsn(ALOAD, 0);
		mv.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
		mv.visitInsn(RETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();
		cw.visitEnd();
		return cw.toByteArray();
	}
}
