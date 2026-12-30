package com.fr3ts0n.prot;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StreamHandlerTest
{
	/**
	 * Run handler on specified input until end of stream
	 *
	 * @param input characters to be received
	 * @return list of received telegrams
	 */
	private static List<String> receive(String input)
	{
		final List<String> received = new ArrayList<>();
		// always report available data, to let the handler read the end of stream (-1)
		ByteArrayInputStream in =
			new ByteArrayInputStream(input.getBytes(StandardCharsets.ISO_8859_1))
			{
				@Override
				public synchronized int available()
				{
					return 1;
				}
			};
		StreamHandler handler = new StreamHandler(in, new ByteArrayOutputStream());
		handler.setMessageHandler(new TelegramListener()
		{
			@Override
			public int handleTelegram(char[] buffer)
			{
				received.add(new String(buffer));
				return 1;
			}
		});
		// returns on end of stream
		handler.run();
		return received;
	}

	@Test
	void run_StopsAtEndOfStream()
	{
		assertEquals(Arrays.asList("4100", "4105"), receive("4100\r4105\r"));
	}

	/**
	 * Zero byte is not the end of stream, and not part of the message
	 * @Verifies AndrOBD/#374
	 */
	@Test
	void run_IgnoresZeroBytes()
	{
		assertEquals(Arrays.asList("4100", "4105"), receive("4100\r\00041\00005\r"));
	}

	/** A closed Bluetooth socket answers "nothing to read" for ever instead of failing */
	private static InputStream silentStream()
	{
		return new InputStream()
		{
			@Override
			public int available()
			{
				return 0;
			}

			@Override
			public int read()
			{
				return -1;
			}
		};
	}

	private static Thread startReceiver(StreamHandler handler) throws InterruptedException
	{
		Thread receiver = new Thread(handler);
		receiver.setDaemon(true);
		receiver.start();
		Thread.sleep(100);
		assertTrue(receiver.isAlive());
		return receiver;
	}

	@Test
	void stop_EndsReceiverOfSilentStream() throws InterruptedException
	{
		StreamHandler handler = new StreamHandler(silentStream(), new ByteArrayOutputStream());
		Thread receiver = startReceiver(handler);
		handler.stop();
		receiver.join(2000);
		assertFalse(receiver.isAlive());
	}

	@Test
	void setStreams_EndsReceiverOfPreviousStream() throws InterruptedException
	{
		StreamHandler handler = new StreamHandler(silentStream(), new ByteArrayOutputStream());
		Thread previous = startReceiver(handler);
		handler.stop();
		handler.setStreams(silentStream(), new ByteArrayOutputStream());
		Thread current = startReceiver(handler);
		previous.join(2000);
		assertFalse(previous.isAlive());
		assertTrue(current.isAlive());
		handler.stop();
	}
}
